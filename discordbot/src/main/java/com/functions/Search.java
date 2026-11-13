package com.functions;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.SongData;
import com.audio.AudioExecutors;
import com.audio.PlaybackSession;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import se.michaelthelin.spotify.model_objects.specification.ArtistSimplified;
import se.michaelthelin.spotify.model_objects.specification.PlaylistTrack;
import se.michaelthelin.spotify.model_objects.specification.Track;

import com.utils.SpotifyUtils;
import com.utils.SpotifyUtils.SpotifyUrlType;
import com.utils.Urls;
import com.utils.YoutubeUtils;
import com.utils.SoundCloudUtils;
import com.utils.AttachmentUtils;

/**
 * Resolves a user query into song metadata and enqueues it.
 *
 * <p>
 * Every network/process call (yt-dlp, Spotify, ffprobe, the YouTube API) runs
 * on
 * {@link AudioExecutors}'s IO pool, never on the JDA gateway thread. The
 * command
 * returns immediately and the "Found ..." reply arrives when the lookup
 * finishes.
 *
 * <p>
 * Playlist loading is bounded by {@link #PLAYLIST_LANES} concurrent lookups: a
 * 500 track Spotify playlist used to spawn 500 simultaneous yt-dlp processes.
 * Every enqueued track checks the guild's {@link PlaybackSession}, so
 * {@code !disconnect} cancels a load in flight.
 */
public class Search {
    private static final Logger logger = LogManager.getLogger(Search.class);

    /** Maximum concurrent yt-dlp lookups while expanding a playlist. */
    private static final int PLAYLIST_LANES = 4;

    /**
     * Entry point, safe to call from the gateway thread: all blocking work is
     * handed to the IO pool.
     *
     * @param query   the raw user query
     * @param client  the bot
     * @param message the triggering message
     * @return a future completed when the query was handled
     */
    public static CompletableFuture<Void> search(String query, JDA client, MessageReceivedEvent message) {
        return AudioExecutors.<Void>supplyIo(() -> {
            // handleQuery() already replies on lookup failures; catching here as
            // well keeps a single error message from being sent twice.
            try {
                handleQuery(query, client, message);
            } catch (Exception e) {
                logger.error("Search failed for query " + query, e);
                Resmessage.error(message, "**Something went wrong while searching :x:**");
            }

            return null;
        }).exceptionally(error -> {
            // only reached if the IO pool rejected the task (pool saturated)
            logger.error("Could not schedule search for query " + query, error);
            Resmessage.error(message, "**Something went wrong while searching :x:**");

            return null;
        });
    }

    /**
     * Dispatches the query to the matching resolver. Runs on the IO pool.
     *
     * @param query   the raw user query
     * @param client  the bot
     * @param message the triggering message
     */
    private static void handleQuery(String query, JDA client, MessageReceivedEvent message) {
        Resmessage.send(message, "🔎 **Searching** `" + query + "`");

        // ---------------------------------
        // YOUTUBE URL
        // ---------------------------------
        if (Urls.isYouTubeURL(query)) {
            SongData songData = YoutubeUtils.getSongDataByUrl(query);

            if (songData == null) {
                Resmessage.error(message, "No results found!");

                return;
            }

            Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");

            QueueHandler.handle(client, message, songData);

            // ---------------------------------
            // SOUNDCLOUD URL
            // ---------------------------------
        } else if (Urls.isSoundCloudURL(query)) {
            SongData songData = SoundCloudUtils.getSongDataByUrl(query);

            if (songData == null) {
                Resmessage.error(message, "No results found!");

                return;
            }

            Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");

            QueueHandler.handle(client, message, songData);

            // ---------------------------------
            // SONG ATTACHMENT (MP3, WAV, etc.) OR DISCORD URL OR JELLYFIN URL
            // ---------------------------------
        } else if (AttachmentUtils.isSongAttachment(query) || AttachmentUtils.isDiscordUrl(query)
                || AttachmentUtils.isJellyfinUrl(query)) {
            handleAttachment(query, client, message);

            // ---------------------------------
            // SPOTIFY TRACK
            // ---------------------------------
        } else if (SpotifyUtils.validateSpotifyUrl(query) == SpotifyUrlType.TRACK) {
            handleSpotifyTrack(query, client, message);

            // ---------------------------------
            // SPOTIFY PLAYLIST
            // ---------------------------------
        } else if (SpotifyUtils.validateSpotifyUrl(query) == SpotifyUrlType.PLAYLIST) {
            handleSpotifyPlaylist(query, client, message);
        } else {
            handleSearchQuery(query, client, message);
        }
    }

    /**
     * Handles attachments, Discord CDN links and Jellyfin URLs.
     *
     * @param query   the direct media URL
     * @param client  the bot
     * @param message the triggering message
     */
    private static void handleAttachment(String query, JDA client, MessageReceivedEvent message) {
        SongData songData;

        try {
            // bounded by ProcessRunner; still blocking, so we are on the IO pool
            songData = AttachmentUtils.createSongData(query).join();
        } catch (Exception e) {
            logger.error("Error probing attachment " + query, e);

            Resmessage.error(message, "Error processing attachment!");

            return;
        }

        if (songData == null) {
            Resmessage.error(message, "Error processing attachment!");

            return;
        }

        Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");
        QueueHandler.handle(client, message, songData);
    }

    /**
     * Handles a Spotify track link by matching it on YouTube.
     *
     * @param query   the Spotify URL
     * @param client  the bot
     * @param message the triggering message
     */
    private static void handleSpotifyTrack(String query, JDA client, MessageReceivedEvent message) {
        Track track = SpotifyUtils.getTrack(query);

        if (track == null) {
            Resmessage.error(message, "No track found!");

            return;
        }

        String search = spotifySearchQuery(track);
        SongData songData = YoutubeUtils.searchSong(search);

        if (songData == null) {
            Resmessage.error(message, "No results found, try redoing the command!");

            return;
        }

        Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");
        QueueHandler.handle(client, message, songData);
    }

    /**
     * Handles a Spotify playlist: enqueues tracks as their lookups complete,
     * with at most {@link #PLAYLIST_LANES} concurrent yt-dlp calls.
     *
     * @param query   the Spotify URL
     * @param client  the bot
     * @param message the triggering message
     */
    private static void handleSpotifyPlaylist(String query, JDA client, MessageReceivedEvent message) {
        List<PlaylistTrack> playlist = SpotifyUtils.getPlaylist(query);

        if (playlist == null) {
            Resmessage.error(message, "No playlist found!");

            return;
        }

        Resmessage.send(message,
                "Found playlist with " + playlist.size() + " tracks. Adding to queue in background...");

        Queue queue = Queues.getQueue(message.getGuild().getId());
        PlaybackSession session = queue != null ? queue.getCurrentSession() : null;

        Semaphore lanes = new Semaphore(PLAYLIST_LANES);

        for (PlaylistTrack playlistTrack : playlist) {
            // cancelled (!disconnect / queue gone): stop expanding
            if (queue == null || !queue.isAcceptingRequests()
                    || (session != null && session.isCancelled())) {
                logger.info("Playlist loading interrupted in guild {}", message.getGuild().getId());

                return;
            }

            Track track = (Track) playlistTrack.getTrack();

            if (track == null) {
                continue;
            }

            String search = spotifySearchQuery(track);

            try {
                lanes.acquire();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

                return;
            }

            AudioExecutors.supplyIo(() -> {
                try {
                    if (session != null && session.isCancelled()) {
                        return null;
                    }

                    SongData songData = YoutubeUtils.searchSong(search);

                    if (songData == null) {
                        logger.warn("No results found for track: " + search);

                        return null;
                    }

                    QueueHandler.handle(client, message, songData, true);

                    return null;
                } finally {
                    lanes.release();
                }
            });
        }

        // report once the whole fan-out has drained
        AudioExecutors.supplyIo(() -> {
            try {
                lanes.acquire(PLAYLIST_LANES);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

                return null;
            }

            if (queue.isAcceptingRequests() && (session == null || !session.isCancelled())) {
                Resmessage.send(message, "✅ Playlist added to the queue! (" + playlist.size() + " tracks)");
            }

            return null;
        });
    }

    /**
     * Builds the YouTube search query for a Spotify track.
     *
     * @param track the Spotify track
     * @return "Song Name Artist1, Artist2"
     */
    private static String spotifySearchQuery(Track track) {
        String artists = String.join(", ",
                Arrays.stream(track.getArtists()).map(ArtistSimplified::getName).toArray(CharSequence[]::new));

        return track.getName() + " " + artists;
    }

    /**
     * Handles a free-text search.
     *
     * @param query   the user text
     * @param client  the bot
     * @param message the triggering message
     */
    private static void handleSearchQuery(String query, JDA client, MessageReceivedEvent message) {
        SongData songData = YoutubeUtils.searchSong(query.toLowerCase());

        if (songData == null) {
            Resmessage.error(message, "No results found!");

            return;
        }

        Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");
        QueueHandler.handle(client, message, songData);
    }
}
