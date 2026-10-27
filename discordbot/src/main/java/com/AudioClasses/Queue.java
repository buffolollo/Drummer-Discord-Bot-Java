package com.AudioClasses;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import com.audio.Notifier;
import com.audio.PlaybackSession;
import com.google.gson.Gson;
import com.functions.PlayStream;
import com.utils.MyAudioSendHandler;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

/**
 * Per-guild playback queue.
 *
 * <p>
 * Thread safety: every read and write of {@link #songs} happens under
 * {@link #lock}. Reads that callers iterate on return immutable
 * {@link List#copyOf} snapshots, so a command rendering the queue can never hit
 * a {@link java.util.ConcurrentModificationException} while a background
 * playlist loader appends tracks.
 *
 * <p>
 * Index 0 is always the currently playing song. Adding appends at the end;
 * advancing removes index 0.
 */
public class Queue {
    /**
     * Guards {@link #songs}, {@link #acceptingRequests} and
     * {@link #currentSession}.
     */
    private final Object lock = new Object();

    private final String guildId;
    private final MessageReceivedEvent message;
    private final Notifier notifier;

    private final List<Song> songs = new ArrayList<>();

    /** Monotonic id of the newest playback session, used to detect staleness. */
    private final AtomicLong sessionCounter = new AtomicLong();

    private volatile boolean acceptingRequests = true;
    private volatile boolean paused;
    private volatile int volume = 100;
    private volatile int addTime;
    private volatile AudioChannel audioChannel;
    private volatile MyAudioSendHandler audioHandler;
    private volatile PlaybackSession currentSession;
    private volatile PlayStream playback;

    public Queue(String guildId, MessageReceivedEvent message) {
        this.guildId = guildId;
        this.message = message;
        this.notifier = Notifier.of(message);
    }

    public String getGuildId() {
        return guildId;
    }

    /**
     * @return the event that created this queue; may be stale, prefer
     *         {@link #getNotifier()} for output
     */
    public MessageReceivedEvent getMessage() {
        return message;
    }

    public Notifier getNotifier() {
        return notifier;
    }

    /*
     * ============================================================
     * Sessions
     * ============================================================
     */

    /**
     * Starts a new playback session, cancelling the previous one. Every
     * background task captures the returned session to detect cancellation.
     *
     * @return a fresh, non-cancelled session
     */
    public PlaybackSession newSession() {
        PlaybackSession session = new PlaybackSession(guildId, sessionCounter.incrementAndGet());

        PlaybackSession previous;

        synchronized (lock) {
            previous = currentSession;
            currentSession = session;
        }

        if (previous != null) {
            previous.cancel();
        }

        return session;
    }

    public PlaybackSession getCurrentSession() {
        return currentSession;
    }

    /**
     * @param session a session captured earlier
     * @return true if this is still the active session and it is not cancelled
     */
    public boolean isCurrentSession(PlaybackSession session) {
        return session != null && session == currentSession && !session.isCancelled();
    }

    /**
     * Cancels the active session so in-flight playlists and FFmpeg processes
     * stop, without removing the queue.
     */
    public void cancelSession() {
        PlaybackSession session = currentSession;

        if (session != null) {
            session.cancel();
        }
    }

    /*
     * ============================================================
     * Song list
     * ============================================================
     */

    /**
     * @return an immutable snapshot of the whole queue, index 0 = current
     */
    public List<Song> getSongs() {
        synchronized (lock) {
            return List.copyOf(songs);
        }
    }

    public int size() {
        synchronized (lock) {
            return songs.size();
        }
    }

    public boolean isEmpty() {
        synchronized (lock) {
            return songs.isEmpty();
        }
    }

    /**
     * @return the currently playing song, or null if the queue is empty
     */
    public Song getCurrentSong() {
        synchronized (lock) {
            return songs.isEmpty() ? null : songs.get(0);
        }
    }

    /**
     * Returns the song at {@code index}, moves it to the front and removes it
     * from its previous position. This is "jump to track".
     *
     * @param index 1-based queue position (1 = first upcoming track)
     * @return the selected song, or null if the index is out of range
     */
    public Song getSongByIndex(int index) {
        synchronized (lock) {
            if (index < 1 || index >= songs.size()) {
                return null;
            }

            Song song = songs.remove(index);
            songs.add(0, song);

            return song;
        }
    }

    /**
     * Jumps to an upcoming track: it becomes the current song and playback
     * restarts from its beginning.
     *
     * @param index 1-based queue position (1 = first upcoming track)
     * @return the selected song, or null if the index is out of range
     */
    public Song gotoSong(int index) {
        return getSongByIndex(index);
    }

    public String getSongsJson() {
        return new Gson().toJson(getSongs());
    }

    public String getSongJson() {
        List<Map<String, Object>> array = new ArrayList<>();

        for (Song song : getSongs()) {
            array.add(song.toMap());
        }

        return new Gson().toJson(array);
    }

    /**
     * Appends a song to the queue.
     *
     * @param song the song to append
     */
    public void addSong(Song song) {
        if (song == null) {
            return;
        }

        synchronized (lock) {
            songs.add(song);
        }
    }

    /**
     * Appends several songs atomically, so a playlist appears all at once
     * instead of growing under the command thread.
     *
     * @param batch the songs to append
     */
    public void addSongs(List<Song> batch) {
        if (batch == null || batch.isEmpty()) {
            return;
        }

        synchronized (lock) {
            for (Song song : batch) {
                if (song != null) {
                    songs.add(song);
                }
            }
        }
    }

    /**
     * Advances the queue: drops the current song.
     *
     * @return the new current song, or null if nothing is left
     */
    public Song removeFirstSong() {
        synchronized (lock) {
            if (songs.isEmpty()) {
                return null;
            }

            songs.remove(0);

            return songs.isEmpty() ? null : songs.get(0);
        }
    }

    /**
     * Removes an upcoming song.
     *
     * <p>
     * The old guard was {@code index > songs.size() - 1}, which rejected the
     * last element (off-by-one); it is now a plain bounds check.
     *
     * @param index 1-based queue position (index 0 is the playing song)
     * @return the removed song, or null if the index is out of range
     */
    public Song removeSong(int index) {
        synchronized (lock) {
            if (index < 1 || index >= songs.size()) {
                return null;
            }

            return songs.remove(index);
        }
    }

    /**
     * Drops every upcoming song, keeping the one currently playing.
     */
    public void clearQueue() {
        synchronized (lock) {
            if (songs.size() > 1) {
                songs.subList(1, songs.size()).clear();
            }
        }
    }

    /**
     * Swaps two upcoming songs.
     *
     * @param song1 first index, at least 1
     * @param song2 second index, at most {@code size - 1}
     * @return 0 on success, -1 if the indices are equal, -2 if the lower index
     *         is below 1, -3 if the higher index is out of range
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

        synchronized (lock) {
            if (max > songs.size() - 1) {
                return -3;
            }

            Song temp = songs.get(song1);
            songs.set(song1, songs.get(song2));
            songs.set(song2, temp);

            return 0;
        }
    }

    /**
     * Shuffles the upcoming songs, leaving the current one in place.
     */
    public void shuffle() {
        synchronized (lock) {
            if (songs.size() < 3) {
                return;
            }

            Random random = new Random();

            // start at index 1: index 0 is the playing song and must not move
            for (int i = songs.size() - 1; i > 1; i--) {
                int randomIndex = 1 + random.nextInt(i);

                Song temp = songs.get(i);
                songs.set(i, songs.get(randomIndex));
                songs.set(randomIndex, temp);
            }
        }
    }

    /**
     * @return an unmodifiable view used for read-only command output
     */
    public List<Song> snapshot() {
        return getSongs();
    }

    public boolean isAcceptingRequests() {
        return acceptingRequests;
    }

    public void setAcceptingRequests(boolean acceptingRequests) {
        this.acceptingRequests = acceptingRequests;
    }

    /*
     * ============================================================
     * Playback state
     * ============================================================
     */

    public AudioChannel getAudioChannel() {
        return audioChannel;
    }

    public void setAudioChannel(AudioChannel audioChannel) {
        this.audioChannel = audioChannel;
    }

    /**
     * @return the active send handler, or null if playback never started
     */
    public MyAudioSendHandler getAudioHandler() {
        return audioHandler;
    }

    public void setAudioHandler(MyAudioSendHandler audioHandler) {
        this.audioHandler = audioHandler;
    }

    public boolean hasAudioHandler() {
        return audioHandler != null;
    }

    /**
     * @return the orchestrator driving this queue, or null before playback
     */
    public PlayStream getPlayback() {
        return playback;
    }

    /**
     * Attaches the orchestrator that drives this queue.
     *
     * @param playback the orchestrator, may be null
     */
    public void setPlayback(PlayStream playback) {
        this.playback = playback;
    }

    /**
     * Atomically claims playback ownership for the given orchestrator.
     *
     * <p>
     * Two concurrent {@code !play} commands can both find the queue unusable
     * and create their own orchestrator. The lock arbitrates: the first claimer
     * wins and starts FFmpeg, the loser is told to abort without spawning a
     * second process.
     *
     * @param candidate the orchestrator wanting ownership
     * @return true when the candidate now owns the queue
     */
    public boolean claimPlayback(PlayStream candidate) {
        synchronized (lock) {
            PlayStream existing = playback;

            if (existing == candidate) {
                return true;
            }

            if (existing != null && existing.isUsable()) {
                return false;
            }

            playback = candidate;

            return true;
        }
    }

    public int getVolume() {
        return volume;
    }

    /**
     * Changes the volume. The caller is responsible for restarting FFmpeg with
     * the new value; this method only records it.
     *
     * @param volume 0..100
     */
    public void setVolume(int volume) {
        this.volume = Math.max(0, Math.min(100, volume));
    }

    /**
     * @return the seek offset in seconds applied to the current track
     */
    public int getAddTime() {
        return addTime;
    }

    public void addTime(int seconds) {
        this.addTime = seconds;
    }

    public boolean isPaused() {
        return paused;
    }

    /**
     * Pauses or resumes playback. Safe when no handler exists yet.
     *
     * @param paused true to pause
     */
    public void setPaused(boolean paused) {
        this.paused = paused;

        MyAudioSendHandler handler = audioHandler;

        if (handler == null) {
            return;
        }

        if (paused) {
            handler.pause();
        } else {
            handler.resume();
        }
    }

    /**
     * Stops playback and releases the FFmpeg process, if any. Safe to call
     * repeatedly and after the handler was already destroyed.
     */
    public void stopPlayback() {
        MyAudioSendHandler handler = audioHandler;

        if (handler != null) {
            handler.destroy();
        }
    }

    /**
     * Full teardown: refuses new requests, cancels the session (so listeners do
     * not advance the queue on EOF) and destroys the handler, which in turn
     * kills FFmpeg. Used on disconnect and at JVM shutdown.
     */
    public void shutdown() {
        acceptingRequests = false;

        cancelSession();

        PlayStream playback = this.playback;

        if (playback != null) {
            playback.shutdown();
        } else {
            stopPlayback();
        }
    }
}
