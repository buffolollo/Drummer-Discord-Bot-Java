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
  private boolean isFirstReadAfterStart = true;
  private final AtomicBoolean isPlaying = new AtomicBoolean(false);
  private final AtomicBoolean isPaused = new AtomicBoolean(false);
  private double volume = 1.0;
  private Process ffmpegProcess;
  private BufferedInputStream ffmpegInputStream;
  private long playbackMilliseconds = 0;

  public MyAudioSendHandler(Queue queue) throws IOException {
    LOGGER.info("MyAudioSendHandler created for queue: " + queue.getGuildId());

    this.queue = queue;

    if (Queues.getQueue(queue.getGuildId()) == null) {
      return;
    }

    startFFmpegProcess(0);

    play();
  }

  private void onStartSong() {
    queue.getMessage().getChannel()
        .sendMessage("**Playing** 🎶 `" + queue.getCurrentSong().getTitle() + "` Now!").queue();
  }

  private String[] addAll(String[] original, String[] additional) {
    String[] result = new String[original.length + additional.length];
    System.arraycopy(original, 0, result, 0, original.length);
    System.arraycopy(additional, 0, result, original.length, additional.length);

    return result;
  }

  private void startFFmpegProcess(int seek) throws IOException {
    Song currentSong = queue.getCurrentSong();
    String url = currentSong.getStreamUrl();

    String[] ffmpegCommand = new String[] {
        YAMLConfig.config.get("ffmpegPath").toString(),
    };

    if (seek > 0) {
      String[] seekOption = new String[] {
          "-ss",
          String.valueOf(seek),
      };

      ffmpegCommand = addAll(ffmpegCommand, seekOption);
    }

    String[] commandOptions = new String[] {
        "-reconnect",
        "1",
        "-reconnect_streamed",
        "1",
        "-reconnect_delay_max",
        "5",
        "-i", url,
        "-analyzeduration",
        "0",
        "-loglevel", "0",
        "-f", "s16be",
        "-ar", "48k",
        "-ac", "2",
        "-"
    };

    ffmpegCommand = addAll(ffmpegCommand, commandOptions);

    ProcessBuilder processBuilder = new ProcessBuilder(ffmpegCommand);

    try {
      ffmpegProcess = processBuilder.start();

      ffmpegInputStream = new BufferedInputStream(ffmpegProcess.getInputStream());

      LOGGER.info("FFmpeg process started successfully.");
    } catch (IOException e) {
      LOGGER.error("Error while starting the FFmpeg process: " + e.getMessage());
    }
  }

  public void skipSong() {
    destroy();

    isFirstReadAfterStart = true;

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

      ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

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

          if (guild == null) {
            return;
          }

          if (guild.getAudioManager().getConnectedChannel() == null) {
            LOGGER.info("Not connected to a voice channel, not leaving the voice channel.");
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

    isFirstReadAfterStart = true;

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

    isFirstReadAfterStart = true;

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

      if (isFirstReadAfterStart) {
        isFirstReadAfterStart = false;

        onStartSong();
      }

      if (bytesRead < AUDIO_FRAME_SIZE) {
        byte[] adjustedBuffer = new byte[bytesRead];
        System.arraycopy(buffer, 0, adjustedBuffer, 0, bytesRead);
        buffer = adjustedBuffer;
      }

      for (int i = 0; i < buffer.length; i += 2) {
        short sample = ByteBuffer.wrap(buffer, i, 2).order(ByteOrder.BIG_ENDIAN).getShort();
        sample = (short) (sample * volume);
        ByteBuffer.wrap(buffer, i, 2).order(ByteOrder.BIG_ENDIAN).putShort(sample);
      }

    } catch (IOException e) {
      e.printStackTrace();
      isPlaying.set(false);
      return ByteBuffer.allocate(0).order(ByteOrder.BIG_ENDIAN);
    }

    ByteBuffer audioData = ByteBuffer.wrap(buffer);
    audioData.order(ByteOrder.BIG_ENDIAN);

    playbackMilliseconds += 20;

    return audioData;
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
}
