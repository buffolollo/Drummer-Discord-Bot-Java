package com.functions;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import com.AudioClasses.SongData;
import com.github.kiulian.downloader.model.videos.VideoInfo;

import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import se.michaelthelin.spotify.model_objects.specification.ArtistSimplified;
import se.michaelthelin.spotify.model_objects.specification.Paging;
import se.michaelthelin.spotify.model_objects.specification.PlaylistTrack;
import se.michaelthelin.spotify.model_objects.specification.Track;

import com.utils.SpotifyUtils;
import com.utils.SpotifyUtils.SpotifyUrlType;
import com.utils.Urls;
import com.utils.Utils;
import com.utils.YoutubeUtils;
import com.utils.AttachmentUtils;

import net.dv8tion.jda.api.JDA;

public class Search {

    public static void search(String query, JDA client, MessageReceivedEvent message) {
        Resmessage.send(message, "🔎 **Searching** `" + query + "`");

        // YOUTUBE URL
        if (Urls.isYouTubeURL(query)) {

            String videoId = Urls.extractVideoId(query);

            VideoInfo videoInfo = YoutubeUtils.getVideoInfo(videoId);

            Resmessage.send(message, "**Found 🎧** `" + videoInfo.details().title() + "`");

            SongData songData = YoutubeUtils.createSongData(videoInfo);

            QueueHandler.handle(client, message, songData);

            //

            // SONG ATTACHMENT
        } else if (AttachmentUtils.isSongAttachment(query) || AttachmentUtils.isDiscordUrl(query)) {
            CompletableFuture<SongData> future = AttachmentUtils.createSongData(query);

            SongData songData;
            try {
                songData = future.get();

                Resmessage.send(message, "**Found 🎧** `" + songData.getTitle() + "`");

                QueueHandler.handle(client, message, songData);
            } catch (InterruptedException | ExecutionException e) {
                e.printStackTrace();

                Resmessage.error(message, "Error processing attachment!");
            }

            // SPOTIFY TRACK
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

            VideoInfo videoInfo = YoutubeUtils.searchSong(q);

            if (videoInfo == null) {
                Resmessage.error(message, "No results found!");

                return;
            }

            Resmessage.send(message, "**Found 🎧** `" + videoInfo.details().title() + "`");

            SongData songData = YoutubeUtils.createSongData(videoInfo);

            QueueHandler.handle(client, message, songData);

            // SPOTIFY PLAYLIST
        } else if (SpotifyUtils.validateSpotifyUrl(query) == SpotifyUrlType.PLAYLIST) {

            Paging<PlaylistTrack> playlist = SpotifyUtils.getPlaylist(query);

            if (playlist == null) {
                message.getChannel().sendMessage("No playlist found!").queue();

                return;
            }

            message.getChannel().sendMessage("Adding Playlist...").queue();

            PlaylistTrack[] tracks = playlist.getItems();

            for (PlaylistTrack track : tracks) {
                if (!Utils.checkVoiceChannel(message)) {
                    break;
                }

                Track t = (Track) track.getTrack();

                String name = t.getName();
                String channelName = String.join(", ",
                        Arrays.stream(t.getArtists()).map(ArtistSimplified::getName).toArray(CharSequence[]::new));

                String q = name + " " + channelName;

                VideoInfo videoInfo = YoutubeUtils.searchSong(q);

                if (videoInfo == null) {
                    continue;
                }

                SongData songData = YoutubeUtils.createSongData(videoInfo);

                QueueHandler.handle(client, message, songData, true);
            }

            message.getChannel().sendMessage("Playlist added!").queue();

        } else {

            VideoInfo videoInfo = YoutubeUtils.searchSong(query);

            if (videoInfo == null) {
                Resmessage.error(message, "No results found!");

                return;
            }

            Resmessage.send(message, "**Found 🎧** `" + videoInfo.details().title() + "`");

            SongData songData = YoutubeUtils.createSongData(videoInfo);

            QueueHandler.handle(client, message, songData);
        }
    }
}
