package com.utils;

import net.dv8tion.jda.api.audio.AudioSendHandler;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;

public class MyAudioSendHandler implements AudioSendHandler {
  private static final int AUDIO_FRAME_SIZE = 3840;
  private static final int SAMPLE_RATE = 48000;
  private static final int CHANNELS = 2;
  private static final String OUTPUT_FORMAT = "s16be";
  private static final Logger LOGGER = Logger.getLogger(MyAudioSendHandler.class.getName());

  private ExecutorService executorService = Executors.newSingleThreadExecutor();
  private Queue queue;
  private final BlockingQueue<ByteBuffer> bufferQueue = new LinkedBlockingQueue<>();
  private final AtomicBoolean isPlaying = new AtomicBoolean(true);
  private final AtomicBoolean isPaused = new AtomicBoolean(false);
  private double volume = 1.0;
  private long startTime;
  private Process ffmpegProcess;
  private Runnable onSongEndCallback;

  public MyAudioSendHandler(Queue queue) throws IOException {
    System.out.println("MyAudioSendHandler created for queue: " + queue.getGuildId());
    this.queue = queue;
    String url = queue.getCurrentSong().getStreamUrl();

    ffmpegProcess = startFfmpegProcess(url);
    executorService.submit(new AudioProcessingThread());
  }

  private Process startFfmpegProcess(String url) throws IOException {
    ProcessBuilder builder = new ProcessBuilder(
        "ffmpeg", "-i", url,
        "-ar", String.valueOf(SAMPLE_RATE),
        "-ac", String.valueOf(CHANNELS),
        "-f", OUTPUT_FORMAT,
        "-compression_level", "0",
        "-");

    return builder.start();
  }

  private class AudioProcessingThread implements Runnable {
    @Override
    public void run() {
      try {
        InputStream inputStream = ffmpegProcess.getInputStream();
        byte[] buffer = new byte[AUDIO_FRAME_SIZE];
        int bytesRead, i = 0;

        while (isPlaying.get() && i < 5) {
          bytesRead = inputStream.read(buffer);

          if (bytesRead == -1) {
            triggerSongEndEvent();
            break;
          }

          while (bytesRead < AUDIO_FRAME_SIZE) {
            int remainingBytes = AUDIO_FRAME_SIZE - bytesRead;
            int readThisTime = Math.min(remainingBytes, buffer.length);
            int totalBytesRead = bytesRead + inputStream.read(buffer, bytesRead, readThisTime);

            if (totalBytesRead == -1) {
              break;
            }

            bytesRead = totalBytesRead;
          }

          if (bytesRead < AUDIO_FRAME_SIZE) {
            break;
          }

          ByteBuffer byteBuffer = ByteBuffer.wrap(buffer.clone());
          byteBuffer.order(ByteOrder.BIG_ENDIAN);
          bufferQueue.put(byteBuffer);

          i++;
        }

        //

        startTime = System.currentTimeMillis();
        queue.getMessage().getChannel()
            .sendMessage("**Playing** 🎶 `" + queue.getCurrentSong().getTitle() + "` Now!").queue();

        //

        while (isPlaying.get()) {
          bytesRead = inputStream.read(buffer);

          if (bytesRead == -1) {
            triggerSongEndEvent();
            System.out.println("a) Song ended -1");
            break;
          }

          while (bytesRead < AUDIO_FRAME_SIZE) {
            int remainingBytes = AUDIO_FRAME_SIZE - bytesRead;
            int readThisTime = Math.min(remainingBytes, buffer.length);
            int totalBytesRead = bytesRead + inputStream.read(buffer, bytesRead, readThisTime);

            if (totalBytesRead == -1) {
              break;
            }

            bytesRead = totalBytesRead;
          }

          if (bytesRead < AUDIO_FRAME_SIZE) {
            System.out.println("b) Song ended -1");
            break;
          }

          ByteBuffer byteBuffer = ByteBuffer.wrap(buffer.clone());
          byteBuffer.order(ByteOrder.BIG_ENDIAN);
          bufferQueue.put(byteBuffer);

          System.out
              .println("Buffer added to queue: " + bufferQueue.size() + " remaining, " + bytesRead + " bytes read");
        }

        System.out.println("Buffer added to queue: " + bufferQueue.size() + " remaining, ");

        while (!bufferQueue.isEmpty() && isPlaying.get()) {
          Thread.sleep(10);
        }

        System.out.println("Buffer added to queue: " + bufferQueue.size() + " remaining, ");

        if (isPlaying.get()) {
          System.out.println("Song ended, skipping to next song");

          skipSong();
        }
      } catch (IOException | InterruptedException e) {
        LOGGER.severe("Error while trying to process the audio, " + e.getMessage());
      }
    }
  }

  public void skipSong() {
    stop();

    executorService.shutdownNow();

    try {
      executorService.awaitTermination(1, java.util.concurrent.TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      LOGGER.severe("Error while trying to stop the audio processing thread, " + e.getMessage());
    }

    bufferQueue.clear();

    Song nextSong = queue.removeFirstSong();

    if (nextSong != null) {
      String url = nextSong.getStreamUrl();

      try {
        ffmpegProcess.waitFor();

        ProcessBuilder builder = new ProcessBuilder(
            "ffmpeg", "-i", url,
            "-ar", String.valueOf(SAMPLE_RATE),
            "-ac", String.valueOf(CHANNELS),
            "-f", OUTPUT_FORMAT,
            "-compression_level", "0",
            "-");

        ffmpegProcess = builder.start();

        executorService = Executors.newSingleThreadExecutor();
        executorService.submit(new AudioProcessingThread());
        play();

      } catch (IOException | InterruptedException e) {
        LOGGER.severe("Error while trying to play the audio, " + e.getMessage());
      }
    } else {
      // triggerSongEndEvent();
      queue.getMessage().getChannel().sendMessage("**Queue is empty!**").queue();

      Queues.removeQueue(queue.getGuildId());
    }
  }

  private void triggerSongEndEvent() {
    if (onSongEndCallback != null) {
      onSongEndCallback.run();
    }
  }

  public boolean canProvide() {
    return !isPaused.get() && !bufferQueue.isEmpty() && isPlaying.get();
  }

  public void pause() {
    isPaused.set(true);
  }

  public void resume() {
    isPaused.set(false);
  }

  @Override
  public ByteBuffer provide20MsAudio() {
    ByteBuffer buffer = bufferQueue.poll();

    if (buffer == null) {
      System.out.println("Buffer is null");

      return ByteBuffer.allocate(AUDIO_FRAME_SIZE);
    }

    ByteBuffer modifiedBuffer = ByteBuffer.allocate(AUDIO_FRAME_SIZE);

    float[] audioData = new float[AUDIO_FRAME_SIZE / 2];

    for (int i = 0; i < audioData.length; i++) {
      audioData[i] = buffer.getShort(i * 2) / 32768.0f;
    }

    for (int i = 0; i < audioData.length; i++) {
      audioData[i] *= volume;
    }

    for (int i = 0; i < audioData.length; i++) {
      short sample = (short) (audioData[i] * 32768.0f);

      modifiedBuffer.putShort(i * 2, sample);
    }

    return modifiedBuffer;
  }

  @Override
  public boolean isOpus() {
    return false;
  }

  public int getPlayingTime() {
    return (int) ((System.currentTimeMillis() - startTime) / 1000);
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
    stop();
    bufferQueue.clear();
    ffmpegProcess.destroyForcibly();
  }
}
