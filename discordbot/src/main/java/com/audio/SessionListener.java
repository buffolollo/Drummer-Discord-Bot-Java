package com.audio;

import com.AudioClasses.Song;

/**
 * Playback lifecycle callbacks.
 *
 * <p>
 * The send handler never talks to Discord or to the queue by itself; it
 * reports what happened to its {@link SessionListener} which is implemented by
 * the orchestrator. This keeps the handler focused on PCM bytes and FFmpeg
 * execution only.
 *
 * <p>
 * All callbacks are invoked from worker threads ({@link AudioExecutors}), never
 * from JDA's audio thread.
 */
public interface SessionListener {

    /**
     * The first PCM frame of a track was buffered and playback is starting.
     *
     * @param song the song now playing
     */
    void onTrackStart(Song song);

    /**
     * A track finished naturally (FFmpeg reached EOF).
     *
     * @param song the song that ended
     */
    void onTrackEnd(Song song);

    /**
     * The queue ran out of songs.
     *
     * @param withError whether the end was caused by a playback failure
     */
    void onQueueEnd(boolean withError);

    /**
     * A transient playback problem worth telling the user about.
     *
     * @param message human readable reason
     */
    void onPlaybackError(String message);
}
