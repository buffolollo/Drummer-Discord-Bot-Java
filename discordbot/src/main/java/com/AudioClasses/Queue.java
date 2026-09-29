package com.AudioClasses;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import com.google.gson.Gson;
import com.utils.MyAudioSendHandler;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

/**
 * Queue class to manage the queue of songs to be played
 */
public class Queue {
    private volatile boolean acceptingRequests = true;
    private String guildId;
    private int volume = 100, addTime;
    private boolean paused/* , loopone, loopall */;
    private MyAudioSendHandler audioHandler;
    private AudioChannel audioChannel;
    private ArrayList<Song> songs = new ArrayList<>();
    private MessageReceivedEvent message;

    public Queue(String guildId, MessageReceivedEvent message) {
        this.guildId = guildId;
        this.message = message;
    }

    // Getters and Setters
    public boolean isAcceptingRequests() {
        return acceptingRequests;
    }

    public void setAcceptingRequests(boolean acceptingRequests) {
        this.acceptingRequests = acceptingRequests;
    }

    public MessageReceivedEvent getMessage() {
        return message;
    }

    public String getGuildId() {
        return guildId;
    }

    public ArrayList<Song> getSongs() {
        return songs;
    }

    public Song getSongByIndex(int index) {
        Song song = songs.get(index);
        setCurrentSong(song);
        songs.remove(index);

        return song;
    }

    public String getSongsJson() {
        Gson gson = new Gson();

        return gson.toJson(songs);
    }

    public String getSongJson() {
        List<Map<String, Object>> array = new ArrayList<>();

        for (Song song : songs) {
            array.add(song.toMap());
        }

        Gson gson = new Gson();

        return gson.toJson(array);
    }

    public AudioChannel getAudioChannel() {
        return audioChannel;
    }

    // setters

    public void setCurrentSong(Song song) {
        songs.set(0, song);
    }

    public void setAudioChannel(AudioChannel audioChannel) {
        this.audioChannel = audioChannel;
    }

    /*
     * Methods to manage the song
     */

    public void setVolume(int volume) {
        this.volume = volume;

        audioHandler.setVolume();
    }

    public int getVolume() {
        return volume;
    }

    public int getAddTime() {
        return addTime;
    }

    /*
     * Methods to manage the queue
     */

    public Song removeSong(int index) {
        if (index < 1 || index > songs.size() - 1) {
            return null;
        }

        return songs.remove(index);
    }

    public void clearQueue() {
        Song currentSong = songs.get(0);

        songs.clear();

        songs.add(currentSong);
    }

    public void addTime(int seconds) {
        addTime = seconds;
    }

    /**
     * Swaps the positions of two songs in the queue.
     * 
     * @param song1 - The index of the first song.
     * @param song2 - The index of the second song.
     * @return - Returns 0 if the songs were successfully swapped. Returns -1 if
     *         the indices are the same. Returns -2 if the minimum index is less
     *         than 1. Returns -3 if the maximum index is greater than the length
     *         of the songs array minus 1.
     */
    public int swapSong(int song1, int song2) {
        if (song1 == song2) {
            return -1;
        }

        int min = Math.min(song1, song2);
        int max = Math.max(song1, song2);

        if (min < 1) {
            return -2;
        }

        if (max > songs.size() - 1) {
            return -3;
        }

        Song temp = songs.get(song1);
        songs.set(song1, songs.get(song2));
        songs.set(song2, temp);

        return 0;
    }

    // Goto a specific song in the queue
    // index is from 1 to songs size
    public void gotoSong(int index) {
        if (index < 1 || index > songs.size()) {
            return;
        }

        audioHandler.playSongByIndex(index);
    }

    // Shuffle the queue
    public void shuffle() {
        if (songs.size() < 3) {
            return;
        }

        Random random = new Random();
        for (int i = songs.size() - 1; i > 1; i--) { // Start shuffling from index 1 non posso cambiare il primo
                                                     // elemendo essendo la canzone corrente
            int randomIndex = 1 + random.nextInt(i);

            Song temp = songs.get(i);
            songs.set(i, songs.get(randomIndex));
            songs.set(randomIndex, temp);
        }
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
}
