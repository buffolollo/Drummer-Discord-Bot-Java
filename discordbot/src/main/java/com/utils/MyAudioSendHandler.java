package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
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
  private static final int AUDIO_FRAME_SIZE = 3840; // 20ms of 48kHz stereo 16-bit audio
  private static final Logger LOGGER = LogManager.getLogger(MyAudioSendHandler.class);

  private Queue queue;
  private final AtomicBoolean isFirstReadAfterStart = new AtomicBoolean(true);
  private final AtomicBoolean isPlaying = new AtomicBoolean(false);
  private final AtomicBoolean isPaused = new AtomicBoolean(false);

  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

  private double volume = 1.0;
  private Process ffmpegProcess;
  private BufferedInputStream ffmpegInputStream;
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
   * FFmpeg Native Opus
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
        "-f", "s16be",
        "-ar", "48k",
        "-ac", "2");

    if (filter != null && !filter.isEmpty()) {
      command.add("-af");
      String filterWithPower = String.format("%s%d", filter, power);
      command.add(filterWithPower);
    }

    Collections.addAll(command, "-");

    return command.toArray(new String[0]);
  }

  /**
   * Cleans up resources used by the FFmpeg process and input stream.
   */
  private void cleanupResources() {
    try {
      if (ffmpegInputStream != null) {
        ffmpegInputStream.close();
        ffmpegInputStream = null;
      }
    } catch (IOException e) {
      LOGGER.error("Error closing FFmpeg input stream", e);
    }

    if (ffmpegProcess != null) {
      ffmpegProcess.destroy();
      try {
        if (ffmpegProcess.isAlive()) {
          ffmpegProcess.waitFor(100, TimeUnit.MILLISECONDS);
          if (ffmpegProcess.isAlive()) {
            ffmpegProcess.destroyForcibly();
          }
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        LOGGER.warn("Interrupted while waiting for FFmpeg process to terminate");
      }
      ffmpegProcess = null;
    }
  }

  private void startFFmpegProcess(int seek) throws IOException {
    startFFmpegProcessSub(seek, null, 0);
  }

  private void startFFmpegProcess(int seek, String filter, int power) throws IOException {
    startFFmpegProcessSub(seek, filter, power);
  }

  private void startFFmpegProcessSub(int seek, String filter, int power) throws IOException {
    Song currentSong = queue.getCurrentSong();
    if (currentSong == null) {
      throw new IllegalStateException("Current song is null");
    }

    String[] ffmpegCommand = buildFFmpegCommand(seek, filter, power);
    ProcessBuilder processBuilder = new ProcessBuilder(ffmpegCommand);

    LOGGER.info("Starting FFmpeg with command: " + String.join(" ", ffmpegCommand));

    try {
      cleanupResources();

      ffmpegProcess = processBuilder.start();

      ffmpegInputStream = new BufferedInputStream(ffmpegProcess.getInputStream());

      LOGGER.info("FFmpeg process started successfully.");
    } catch (IOException e) {
      LOGGER.error("Error while starting the FFmpeg process: " + e.getMessage());
    }
  }

  /*
   * ============================================================
   * Song Handling
   * ============================================================
   */

  public void skipSong() {
    destroy();

    isFirstReadAfterStart.set(true);

    Song nextSong = queue.removeFirstSong();

    if (nextSong != null) {
      try {
        startFFmpegProcess(0);

        play();
      } catch (IOException e) {
        LOGGER.error("Error while trying to play the audio, " + e.getMessage());
      }
    } else {
      stop();

      Resmessage.send(queue.getMessage(), "**No queue, there are no more songs to play!**");

      String guildId = queue.getGuildId();
      JDA jda = queue.getMessage().getJDA();
      Queues.removeQueue(queue.getGuildId());

      int seconds = Integer.parseInt(YAMLConfig.config.get("leaveOnEndQueue").toString());
      LOGGER.info("Leaving the voice channel in {} seconds for guild {}", seconds, guildId);

      scheduler.schedule(() -> {
        try {
          Queue currentQueue = Queues.getQueue(queue.getGuildId());

          if (currentQueue != null) {
            LOGGER.info("Queue is not null, not leaving the voice channel.");
            return;
          }

          Guild guild = jda.getGuildById(guildId);
          if (guild == null || guild.getAudioManager().getConnectedChannel() == null) {
            LOGGER.info("Not connected to a voice channel, not leaving.");
            return;
          }

          guild.getAudioManager().closeAudioConnection();
          LOGGER.info("Left the voice channel for guild {}", guildId);
        } catch (Exception e) {
          LOGGER.error("Error while trying to leave the voice channel.", e);
        } finally {
          scheduler.shutdown();
        }
      }, seconds, TimeUnit.SECONDS);

    }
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
        LOGGER.error("Error while trying to play the audio, " + e.getMessage());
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
        LOGGER.error("Error while trying to play the audio, " + e.getMessage());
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
        LOGGER.error("Error while trying to play the audio, " + e.getMessage());
      }
    }
  }

  public boolean canProvide() {
    return !isPaused.get() && isPlaying.get();
  }

  @Override
  public ByteBuffer provide20MsAudio() {
    byte[] buffer = new byte[AUDIO_FRAME_SIZE];

    try {
      int bytesRead = ffmpegInputStream.read(buffer);

      if (bytesRead == -1) {
        skipSong();
        return ByteBuffer.allocate(0).order(ByteOrder.BIG_ENDIAN);
      }

      if (isFirstReadAfterStart.compareAndSet(true, false)) {
        onStartSong();
      }

      // Adjust the buffer size if less than AUDIO_FRAME_SIZE
      // This is to handle the case where the stream ends before we read a full frame
      // and we need to send the remaining bytes to the audio player
      if (bytesRead < AUDIO_FRAME_SIZE) {
        byte[] adjustedBuffer = new byte[bytesRead];
        System.arraycopy(buffer, 0, adjustedBuffer, 0, bytesRead);
        buffer = adjustedBuffer;
      }

      // Adjust the volume
      // The volume is a double between 0.0 and 1.0
      for (int i = 0; i < buffer.length; i += 2) {
        short sample = (short) ((buffer[i] << 8) | (buffer[i + 1] & 0xFF));
        sample = (short) (sample * volume);
        buffer[i] = (byte) (sample >> 8);
        buffer[i + 1] = (byte) sample;
      }

      playbackMilliseconds += 20;
      return ByteBuffer.wrap(buffer).order(ByteOrder.BIG_ENDIAN);
    } catch (IOException e) {
      LOGGER.error("Error while providing audio data", e);
      isPlaying.set(false);
      return ByteBuffer.allocate(0).order(ByteOrder.BIG_ENDIAN);
    }
  }

  @Override
  public boolean isOpus() {
    return false;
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

  public void setVolume(int volume) {
    this.volume = (double) volume / 100.0;
  }

  public void play() {
    isPlaying.set(true);
  }

  public void stop() {
    isPlaying.set(false);
    ffmpegProcess.destroy();
    playbackMilliseconds = 0;
  }

  public void destroy() {
    isPlaying.set(false);
    ffmpegProcess.destroyForcibly();
    playbackMilliseconds = 0;
  }

  private void onStartSong() {
    queue.getMessage().getChannel()
        .sendMessage("**Playing** 🎶 `" + queue.getCurrentSong().getTitle() + "` Now!").queue();
  }
}
