package com.AudioClasses;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import com.google.gson.Gson;
import com.utils.MyAudioSendHandler;

import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.managers.AudioManager;

/**
 * Queue class to manage the queue of songs to be played
 */
public class Queue {
    private String guildId;
    private int volume/* , addTime */;
    private boolean paused/* , loopone, loopall */;
    private MyAudioSendHandler audioHandler;
    private ArrayList<Song> songs = new ArrayList<>();
    private MessageReceivedEvent message;
    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> scheduledFuture;

    public Queue(String guildId, MessageReceivedEvent message) {
        this.guildId = guildId;
        this.message = message;

        checkStartPlaying();
    }

    // Getters and Setters

    public MessageReceivedEvent getMessage() {
        return message;
    }

    public String getGuildId() {
        return guildId;
    }

    public ArrayList<Song> getSongs() {
        return songs;
    }

    public String getSongsJson() {
        Gson gson = new Gson();

        return gson.toJson(songs);
    }

    public String geSongJson() {
        List<Map<String, Object>> array = new ArrayList<>();

        for (Song song : songs) {
            array.add(song.toMap());
        }

        Gson gson = new Gson();

        return gson.toJson(array);
    }

    /*
     * Methods to manage the song
     */

    public void setVolume(int volume) {
        if (volume < 0 || volume > 100) {
            return;
        }

        this.volume = volume;

        audioHandler.setVolume(volume);
    }

    public int getVolume() {
        return volume;
    }

    /*
     * Methods to manage the queue
     */

    // Shuffle the queue
    public void shuffle() {
        if (songs.size() < 2) {
            return;
        }

        Song currentSong = songs.get(0);
        songs.remove(0);

        for (int i = 0; i < songs.size(); i++) {
            int randomIndex = (int) (Math.random() * songs.size());

            Song temp = songs.get(i);
            songs.set(i, songs.get(randomIndex));
            songs.set(randomIndex, temp);
        }

        songs.add(0, currentSong);
    }

    // Method to push a song to the stack
    public synchronized void addSong(Song song) {
        songs.add(song);
    }

    // Method to pop the last pushed song from the stack
    public synchronized Song removeFirstSong() {
        if (songs.isEmpty()) {
            return null;
        }

        songs.remove(0);

        if (songs.isEmpty()) {
            return null;
        }

        return songs.get(0);
    }

    /**
     * Get the current song
     * 
     * @return the current song
     */
    public synchronized Song getCurrentSong() {
        return songs.get(0);
    }

    /**
     * Get the queue
     * 
     * @return the queue
     */
    public synchronized void clearQueue() {
        songs.clear();
    }

    public MyAudioSendHandler getAudioHandler() {
        return audioHandler;
    }

    public void setAudioHandler(MyAudioSendHandler audioHandler) {
        this.audioHandler = audioHandler;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;

        if (paused) {
            audioHandler.pause();
        } else {
            audioHandler.resume();
        }
    }

    public void checkStartPlaying() {
        scheduler = Executors.newSingleThreadScheduledExecutor();

        scheduledFuture = scheduler.scheduleAtFixedRate(() -> {
            AudioManager audioManager = message.getGuild().getAudioManager();
            if (audioManager.isConnected() && audioManager.getSendingHandler() != null) {
                System.out.println("Bot started playing audio in voice channel");
                // Cancel the scheduled task to avoid repeated prints
                scheduledFuture.cancel(true);
            }
        }, 0, 500, TimeUnit.MILLISECONDS);
    }
}
