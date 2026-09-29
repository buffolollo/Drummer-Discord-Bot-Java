package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.Jedis;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import com.AudioClasses.Filter;
import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.functions.Resmessage;

public class MyAudioSendHandler implements AudioSendHandler {
  private static final int AUDIO_FRAME_SIZE = 3840;
  private static final Logger LOGGER = LogManager.getLogger(MyAudioSendHandler.class);

  private static final int MAX_RETRY_ATTEMPTS = 2;
  private int currentRetryAttempt = 0;

  private Queue queue;

  private final AtomicBoolean isFirstReadAfterStart = new AtomicBoolean(true);
  private final AtomicBoolean isPlaying = new AtomicBoolean(false);
  private final AtomicBoolean isPaused = new AtomicBoolean(false);

  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

  private Process ffmpegProcess;
  private BufferedInputStream ffmpegInputStream;

  // private double volume = 1.0;
  private long playbackMilliseconds = 0;

  public MyAudioSendHandler(Queue queue) throws IOException {
    if (queue == null) {
      throw new IllegalArgumentException("Queue cannot be null");
    }

    LOGGER.info("MyAudioSendHandler created for queue: " + queue.getGuildId());

    this.queue = queue;

    if (Queues.getQueue(queue.getGuildId()) == null) {
      return;
    }

    startFFmpegProcess(0);
    play();
  }

  /*
   * ============================================================
   * FFmpeg PCM Audio Handling
   * ============================================================
   */

  private String[] buildFFmpegCommand(int seek, Filter filter) {
    List<String> command = new ArrayList<>();
    command.add(YAMLConfig.config.get("ffmpegPath").toString());

    if (seek > 0) {
      command.add("-ss");
      command.add(String.valueOf(seek));
    }

    Collections.addAll(command,
        "-reconnect", "1",
        "-reconnect_streamed", "1",
        "-reconnect_delay_max", "5",
        "-i", queue.getCurrentSong().getStreamUrl(),
        "-analyzeduration", "0",
        "-loglevel", "0",
        "-vn");

    double volume = queue.getVolume() / 100.0;
    StringBuilder filterBuilder = new StringBuilder("volume=").append(volume);

    // Apply the filter if it's not null and not empty
    if (filter != null) {
      LOGGER.info("Applying filter: {} with power: {}", filter.getName(), filter.getPower());
      String filterValue = filter.getValue();
      filterBuilder.append(",").append(filterValue);

      if (filter.isNeedPower()) {
        filterBuilder.append(filter.getPower());
      }
    }

    command.add("-af");
    command.add(filterBuilder.toString());

    Collections.addAll(command,
        "-c:a", "pcm_s16be", // Use PCM 16-bit Big Endian codec
        "-ar", "48000", // 48 kHz
        "-ac", "2", // Stereo
        "-f", "s16be", // Format as raw PCM
        "pipe:1");

    return command.toArray(new String[0]);
  }

  private synchronized void startFFmpegProcessSub(int seek, Filter filter) throws IOException {
    Song currentSong = queue.getCurrentSong();

    if (currentSong == null) {
      throw new IllegalStateException("Current song is null");
    }

    cleanupResources();

    String[] cmd = buildFFmpegCommand(seek, filter);
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectErrorStream(true);

    LOGGER.info("Starting FFmpeg (PCM): {}", String.join(" ", cmd));

    ffmpegProcess = pb.start();
    ffmpegInputStream = new BufferedInputStream(ffmpegProcess.getInputStream());
  }

  private void startFFmpegProcess(int seek) throws IOException {
    startFFmpegProcessSub(seek, null);
  }

  private void startFFmpegProcess(int seek, Filter filter) throws IOException {
    startFFmpegProcessSub(seek, filter);
  }

  /**
   * Cleans up resources used by the FFmpeg process and input stream.
   */
  private synchronized void cleanupResources() {
    try {
      if (ffmpegInputStream != null) {
        ffmpegInputStream.close();
        ffmpegInputStream = null;
      }
    } catch (IOException e) {
      LOGGER.warn("Error closing FFmpeg stream", e);
    }

    if (ffmpegProcess != null) {
      ffmpegProcess.destroy();
      try {
        if (!ffmpegProcess.waitFor(200, TimeUnit.MILLISECONDS)) {
          ffmpegProcess.destroyForcibly();
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      ffmpegProcess = null;
    }
  }

  /*
   * ============================================================
   * AudioSendHandler
   * ============================================================
   */

  @Override
  public boolean canProvide() {
    return isPlaying.get() && !isPaused.get();
  }

  @Override
  public ByteBuffer provide20MsAudio() {
    if (ffmpegInputStream == null)
      return null;

    try {
      byte[] pcmFrame = ffmpegInputStream.readNBytes(AUDIO_FRAME_SIZE);

      if (pcmFrame.length < AUDIO_FRAME_SIZE) {
        LOGGER.warn("Incomplete audio read. {} bytes read out of {}. The stream may have ended, or an error occurred.",
            pcmFrame.length, AUDIO_FRAME_SIZE);

        if (pcmFrame.length == 0 && getPlayingTime() < 5) {
          LOGGER.error(
              "Failed to read at the beginning of the song (current duration: {}s). The stream may have expired.",
              getPlayingTime());
          handleStreamError();
          return null;
        }

        skipSong(false);
        return null;
      }

      if (isFirstReadAfterStart.compareAndSet(true, false)) {
        onStartSong();
      }

      playbackMilliseconds += 20;
      return ByteBuffer.wrap(pcmFrame);
    } catch (IOException e) {
      LOGGER.error("Error providing PCM audio", e);
      isPlaying.set(false);
      handleStreamError();
      return null;
    }
  }

  @Override
  public boolean isOpus() {
    return false;
  }

  /*
   * ============================================================
   * Playback Controls
   * ============================================================
   */

  public void play() {
    isPlaying.set(true);
  }

  public void stop() {
    isPlaying.set(false);

    if (ffmpegProcess != null) {
      ffmpegProcess.destroy();
    }

    playbackMilliseconds = 0;
    cleanupResources();
  }

  public void pause() {
    isPaused.compareAndSet(false, true);
  }

  public void resume() {
    isPaused.compareAndSet(true, false);
  }

  public int getPlayingTime() {
    return (int) (Math.ceil(playbackMilliseconds / 1000));
  }

  public void setVolume() {
    restartWithCurrentTime();
  }

  public void destroy() {
    isPlaying.set(false);
    if (ffmpegProcess != null) {
      ffmpegProcess.destroyForcibly();
    }
    playbackMilliseconds = 0;
    cleanupResources();
  }

  /*
   * ============================================================
   * Song Management
   * ============================================================
   */

  private void restartWithCurrentTime() {
    int absoluteSeconds = getPlayingTime() + queue.getAddTime();

    destroy();

    try {
      startFFmpegProcess(absoluteSeconds);

      queue.addTime(absoluteSeconds);

      play();
    } catch (IOException e) {
      LOGGER.error("Error restarting with new volume", e);
    }
  }

  public void skipSong(boolean withError) {
    stop();
    currentRetryAttempt = 0;
    isFirstReadAfterStart.set(true);

    Song nextSong = queue.removeFirstSong();

    if (nextSong != null) {
      try {
        startFFmpegProcess(0, null);
        play();
      } catch (IOException e) {
        LOGGER.error("Error playing next song", e);
      }
    } else {
      handleQueueEnd(withError);
    }
  }

  private void handleQueueEnd(boolean withError) {
    if (withError) {
      Resmessage.error(queue.getMessage(), "**Error playing the last song!**");
    } else {
      Resmessage.send(queue.getMessage(), "**No more songs in the queue!**");
    }

    String guildId = queue.getGuildId();
    JDA jda = queue.getMessage().getJDA();
    Queues.removeQueue(guildId);

    int seconds = Integer.parseInt(
        YAMLConfig.config.get("leaveOnEndQueue").toString());

    scheduler.schedule(() -> {
      try {
        if (Queues.getQueue(guildId) != null)
          return;

        Guild guild = jda.getGuildById(guildId);
        if (guild != null && guild.getAudioManager().getConnectedChannel() != null) {
          guild.getAudioManager().closeAudioConnection();
          LOGGER.info("Left voice channel for guild {}", guildId);
        }
      } catch (Exception e) {
        LOGGER.error("Error leaving voice channel", e);
      }
    }, seconds, TimeUnit.SECONDS);
  }

  private void handleStreamError() {
    queue.getMessage().getChannel().sendMessage("⚠️ Error playing the song. Attempting to recover...").queue();

    if (currentRetryAttempt < MAX_RETRY_ATTEMPTS) {
      currentRetryAttempt++;
      LOGGER.info("Attempt to recover the stream failed. Attempt {} to {}", currentRetryAttempt,
          MAX_RETRY_ATTEMPTS);

      try {
        Song currentSong = queue.getCurrentSong();
        if (currentSong != null) {
          LOGGER.info("Generate new URL for video ID: {}", currentSong.getId());
          String newStreamUrl = YoutubeUtils.getStreamUrlByUrl(currentSong.getUrl());

          if (newStreamUrl != null && !newStreamUrl.isEmpty()) {
            currentSong.setStreamUrl(newStreamUrl);

            try {
              Jedis jedis = Redis.getJedis();
              if (jedis != null) {
                jedis.del("youtube:" + currentSong.getId());
                jedis.del("youtube:" + currentSong.getQuery());
              }
            } catch (Exception e) {
              LOGGER.error("Error deleting cached video info ", e);
            }

            int resumeTime = getPlayingTime() + queue.getAddTime();
            LOGGER.info("Resume playback from {} seconds with the new stream URL.", resumeTime);

            isFirstReadAfterStart.set(false);

            startFFmpegProcessSub(resumeTime, null);
            play();
          } else {
            LOGGER.error("Failed to generate a new stream URL for video ID: {}", currentSong.getId());
            skipSong(true);
          }
        }
      } catch (Exception e) {
        LOGGER.error("Error while trying to recover the stream", e);
        Resmessage.error(queue.getMessage(), "⚠️ Error playing the song.");
        skipSong(true);
      }
    } else {
      LOGGER.error("Reached the maximum number of attempts to recover. Skipping to the next song.");
      Resmessage.error(queue.getMessage(), "⚠️ Error playing the song. Skipping to the next song.");

      skipSong(true);
    }
  }

  public void playSongByIndex(int index) {
    destroy();

    isFirstReadAfterStart.set(true);

    Song nextSong = queue.getSongByIndex(index);

    if (nextSong != null) {
      try {
        startFFmpegProcess(0);
        play();
      } catch (IOException e) {
        LOGGER.error("Error while trying to play the audio: " + e.getMessage());
      }
    }
  }

  public void seek(int seek) {
    destroy();

    isFirstReadAfterStart.set(true);

    Song currentSong = queue.getCurrentSong();

    if (currentSong != null) {
      try {
        startFFmpegProcess(seek);
        queue.addTime(seek);
        play();
      } catch (IOException e) {
        LOGGER.error("Error while trying to play the audio: " + e.getMessage());
      }
    }
  }

  public void setFilter(Filter filter) {
    int currentTime = getPlayingTime() + queue.getAddTime();

    destroy();
    isFirstReadAfterStart.set(false);
    Song currentSong = queue.getCurrentSong();

    if (currentSong != null) {
      try {
        startFFmpegProcess(currentTime, filter);

        queue.addTime(currentTime);
        play();

        if (filter != null) {
          queue.getMessage().getChannel()
              .sendMessage("✅ **Filter applied:** `" + filter.getName() + "`").queue();
        } else {
          queue.getMessage().getChannel()
              .sendMessage("✅ **Filters removed!** Normal playback resumed.").queue();
        }
      } catch (IOException e) {
        LOGGER.error("Error while trying to play the audio: " + e.getMessage());

        queue.getMessage().getChannel()
            .sendMessage("⚠️ **Errore durante l'applicazione del filtro!**").queue();
      }
    }
  }

  private void onStartSong() {
    queue.getMessage().getChannel()
        .sendMessage("**Playing** 🎶 `" + queue.getCurrentSong().getTitle() + "` Now!").queue();
  }
}