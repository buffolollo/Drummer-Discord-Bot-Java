package com.utils;

import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.unions.AudioChannelUnion;
import net.dv8tion.jda.api.managers.AudioManager;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.functions.Resmessage;

public class MyAudioSendHandler implements AudioSendHandler {
  private static final int AUDIO_FRAME_SIZE = 3840;
  private static final Logger LOGGER = Logger.getLogger(MyAudioSendHandler.class.getName());

  private Queue queue;
  private boolean isFirstReadAfterStart = true;
  private final AtomicBoolean isPlaying = new AtomicBoolean(true);
  private final AtomicBoolean isPaused = new AtomicBoolean(false);
  private double volume = 1.0;
  private long startTime, pauseStartTime, totalPausedTime;
  private Process ffmpegProcess;
  private InputStream ffmpegInputStream;

  public MyAudioSendHandler(Queue queue) throws IOException {
    System.out.println("MyAudioSendHandler created for queue: " + queue.getGuildId());

    this.queue = queue;

    if (Queues.getQueue(queue.getGuildId()) == null) {
      return;
    }

    if (!isBotInVoiceChannel()) {
      return;
    }

    startFFmpegProcess();
  }

  private boolean isBotInVoiceChannel() {
    Guild guild = queue.getMessage().getJDA().getGuildById(queue.getGuildId());
    if (guild == null) {
      return false;
    }

    AudioManager audioManager = guild.getAudioManager();
    AudioChannelUnion botVoiceChannel = audioManager.getConnectedChannel();

    return botVoiceChannel != null;
  }

  private void onStartSong() {
    queue.getMessage().getChannel()
        .sendMessage("**Playing** 🎶 `" + queue.getCurrentSong().getTitle() + "` Now!").queue();

    totalPausedTime = 0;
    startTime = System.currentTimeMillis();
  }

  private void startFFmpegProcess() throws IOException {
    String url = queue.getCurrentSong().getStreamUrl();

    String[] ffmpegCommand = new String[] {
        "ffmpeg",
        "-reconnect",
        "1",
        "-reconnect_streamed",
        "1",
        "-reconnect_delay_max",
        "5",
        "-i", url,
        "-analyzeduration",
        "0",
        "-loglevel",
        "0",
        "-f", "s16be",
        "-ar", "48k",
        "-ac", "2",
        "-"
    };

    ProcessBuilder processBuilder = new ProcessBuilder(ffmpegCommand);

    try {
      ffmpegProcess = processBuilder.start();

      ffmpegInputStream = ffmpegProcess.getInputStream();
    } catch (IOException e) {
      LOGGER.severe("Error while starting the FFmpeg process: " + e.getMessage());
    }
  }

  public void skipSong() {
    destroy();

    isFirstReadAfterStart = true;

    Song nextSong = queue.removeFirstSong();

    if (nextSong != null) {
      try {
        startFFmpegProcess();

        play();
      } catch (IOException e) {
        LOGGER.severe("Error while trying to play the audio, " + e.getMessage());
      }
    } else {
      Resmessage.send(queue.getMessage(), "**Queue is empty!**");

      Queues.removeQueue(queue.getGuildId());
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
        System.out.println("End of stream reached");
        skipSong();
      } else {
        if (isFirstReadAfterStart) {
          isFirstReadAfterStart = false;
          onStartSong();
        }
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
    }

    ByteBuffer audioData = ByteBuffer.wrap(buffer);
    audioData.order(ByteOrder.BIG_ENDIAN);

    return audioData;
  }

  @Override
  public boolean isOpus() {
    return false;
  }

  public void pause() {
    if (isPaused.compareAndSet(false, true)) {
      pauseStartTime = System.currentTimeMillis();
    }
  }

  public void resume() {
    if (isPaused.compareAndSet(true, false)) {
      totalPausedTime += System.currentTimeMillis() - pauseStartTime;
    }
  }

  public int getPlayingTime() {
    long currentTime = System.currentTimeMillis();
    long effectivePlayingTime = currentTime - startTime - totalPausedTime;

    if (isPaused.get()) {
      effectivePlayingTime -= currentTime - pauseStartTime;
    }

    return (int) (effectivePlayingTime / 1000);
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
  }

  public void destroy() {
    isPlaying.set(false);
    ffmpegProcess.destroyForcibly();
  }
}
