package com.functions;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.SongData;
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
import com.utils.AttachmentUtils;

import net.dv8tion.jda.api.JDA;

public class Search {
    private static final Logger logger = LogManager.getLogger(YoutubeUtils.class);

    public static void search(String query, JDA client, MessageReceivedEvent message) {
        Resmessage.send(message, "🔎 **Searching** `" + query + "`");

        // ---------------------------------
        // YOUTUBE URL
        // ---------------------------------
        if (Urls.isYouTubeURL(query)) {
            SongData songData = YoutubeUtils.getSongDataByUrl(query);

            Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");

            QueueHandler.handle(client, message, songData);

            //

            // ---------------------------------
            // SONG ATTACHMENT (MP3, WAV, etc.) OR DISCORD URL OR JELLYFIN URL
            // ---------------------------------
        } else if (AttachmentUtils.isSongAttachment(query) || AttachmentUtils.isDiscordUrl(query)
                || AttachmentUtils.isJellyfinUrl(query)) {
            AttachmentUtils.createSongData(query).thenAccept(songData -> {
                if (songData != null) {
                    Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");
                    QueueHandler.handle(client, message, songData);
                } else {
                    Resmessage.error(message, "Error processing attachment!");
                }
            });

            // ---------------------------------
            // SPOTIFY TRACK
            // ---------------------------------
        } else if (SpotifyUtils.validateSpotifyUrl(query) == SpotifyUrlType.TRACK) {

            Track track = SpotifyUtils.getTrack(query);

            if (track == null) {
                message.getChannel().sendMessage("No track found!").queue();

                return;
            }

            String name = track.getName();
            String channelName = String.join(", ",
                    Arrays.stream(track.getArtists()).map(ArtistSimplified::getName).toArray(CharSequence[]::new));

            String q = name + " " + channelName;

            SongData songData = YoutubeUtils.searchSong(q);

            if (songData == null) {
                Resmessage.error(message, "No results found, try redoing the command!");

                return;
            }

            Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");

            QueueHandler.handle(client, message, songData);

            // ---------------------------------
            // SPOTIFY PLAYLIST
            // ---------------------------------
        } else if (SpotifyUtils.validateSpotifyUrl(query) == SpotifyUrlType.PLAYLIST) {

            List<PlaylistTrack> playlist = SpotifyUtils.getPlaylist(query);

            if (playlist == null) {
                message.getChannel().sendMessage("No playlist found!").queue();

                return;
            }

            Resmessage.send(message,
                    "Found playlist with " + playlist.size() + " tracks. Adding to queue in background...");

            Queue queue = Queues.getQueue(message.getGuild().getId());

            CompletableFuture.runAsync(() -> {
                int added = 0;

                for (PlaylistTrack track : playlist) {
                    if (queue == null || !queue.isAcceptingRequests()) {
                        logger.info("Playlist loading interrupted by !dis command.");
                        break;
                    }

                    Track t = (Track) track.getTrack();

                    String name = t.getName();
                    String channelName = String.join(", ",
                            Arrays.stream(t.getArtists()).map(ArtistSimplified::getName).toArray(CharSequence[]::new));

                    String q = name + " " + channelName; // Example: "Song Name Artist1, Artist2"
                    SongData songData = YoutubeUtils.searchSong(q);

                    if (songData == null) {
                        logger.warn("No results found for track: " + q);
                        continue;
                    }

                    QueueHandler.handle(client, message, songData, true);
                    added++;
                }

                if (queue != null && queue.isAcceptingRequests()) {
                    message.getChannel().sendMessage("✅ Playlist added to the queue! (" + added + " tracks)").queue();
                }
            });
        } else {
            // ---------------------------------
            // SEARCH QUERY
            // ---------------------------------

            // to lower case
            query = query.toLowerCase();

            SongData songData = YoutubeUtils.searchSong(query);

            if (songData == null) {
                Resmessage.error(message, "No results found!");

                return;
            }

            Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");

            QueueHandler.handle(client, message, songData);
        }
    }
}
