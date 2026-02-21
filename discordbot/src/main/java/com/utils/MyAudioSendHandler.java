package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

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

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.functions.Resmessage;

public class MyAudioSendHandler implements AudioSendHandler {
  private static final int AUDIO_FRAME_SIZE = 3840;
  private static final Logger LOGGER = LogManager.getLogger(MyAudioSendHandler.class);

  private Queue queue;

  private final AtomicBoolean isFirstReadAfterStart = new AtomicBoolean(true);
  private final AtomicBoolean isPlaying = new AtomicBoolean(false);
  private final AtomicBoolean isPaused = new AtomicBoolean(false);

  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

  private Process ffmpegProcess;
  private BufferedInputStream ffmpegInputStream;

  private double volume = 1.0;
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

  private String[] buildFFmpegCommand(int seek, String filter, int power) {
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

    // Combine all audio filters into a single -af argument
    StringBuilder filterBuilder = new StringBuilder("volume=").append(volume);
    if (filter != null && !filter.isEmpty()) {
      filterBuilder.append(",").append(filter).append(power);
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

  private synchronized void startFFmpegProcessSub(int seek, String filter, int power) throws IOException {
    Song currentSong = queue.getCurrentSong();

    if (currentSong == null) {
      throw new IllegalStateException("Current song is null");
    }

    cleanupResources();

    String[] cmd = buildFFmpegCommand(seek, filter, power);
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectErrorStream(true);

    LOGGER.info("Starting FFmpeg (PCM): {}", String.join(" ", cmd));

    ffmpegProcess = pb.start();
    ffmpegInputStream = new BufferedInputStream(ffmpegProcess.getInputStream());
  }

  private void startFFmpegProcess(int seek) throws IOException {
    startFFmpegProcessSub(seek, null, 0);
  }

  private void startFFmpegProcess(int seek, String filter, int power) throws IOException {
    startFFmpegProcessSub(seek, filter, power);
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
        skipSong();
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
    return (int) (playbackMilliseconds / 1000);
  }

  public void setVolume(int volumePercent) {
    this.volume = Math.max(0, volumePercent) / 100.0;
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

  public void skipSong() {
    stop();
    isFirstReadAfterStart.set(true);

    Song nextSong = queue.removeFirstSong();

    if (nextSong != null) {
      try {
        startFFmpegProcess(0, null, 0);
        play();
      } catch (IOException e) {
        LOGGER.error("Error playing next song", e);
      }
    } else {
      handleQueueEnd();
    }
  }

  private void handleQueueEnd() {
    Resmessage.send(queue.getMessage(),
        "**No queue, there are no more songs to play!**");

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

  public void playSongByIndex(int index) {
    destroy();

    isFirstReadAfterStart.set(true);

    Song nextSong = queue.getSongs().get(index);
    queue.setCurrentSong(nextSong);
    queue.getSongs().remove(index);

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

  public void setFilter(String filter, int power) {
    int currentTime = getPlayingTime() + queue.getAddTime();

    destroy();

    isFirstReadAfterStart.set(true);

    Song currentSong = queue.getCurrentSong();

    if (currentSong != null) {
      try {
        LOGGER.info("Applying filter {} with power {} at time {}", filter, power, currentTime);
        startFFmpegProcess(currentTime, filter, power);
        play();
      } catch (IOException e) {
        LOGGER.error("Error while trying to play the audio: " + e.getMessage());
      }
    }
  }

  private void onStartSong() {
    queue.getMessage().getChannel()
        .sendMessage("**Playing** 🎶 `" + queue.getCurrentSong().getTitle() + "` Now!").queue();
  }
}