package com.utils;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.regex.Pattern;

import org.apache.hc.core5.http.ParseException;

import se.michaelthelin.spotify.SpotifyApi;
import se.michaelthelin.spotify.exceptions.SpotifyWebApiException;
import se.michaelthelin.spotify.exceptions.detailed.UnauthorizedException;
import se.michaelthelin.spotify.model_objects.credentials.ClientCredentials;
import se.michaelthelin.spotify.model_objects.specification.Paging;
import se.michaelthelin.spotify.model_objects.specification.PlaylistTrack;
import se.michaelthelin.spotify.model_objects.specification.Track;
import se.michaelthelin.spotify.requests.authorization.client_credentials.ClientCredentialsRequest;
import se.michaelthelin.spotify.requests.data.playlists.GetPlaylistsItemsRequest;

public class SpotifyUtils {
    private static final String CLIENT_ID = "5c306e71069d4ad7b72a2df69d057dd7";
    private static final String CLIENT_SECRET = "8dd68505be6a4cab9bb8bd2de21d9aac";
    private static SpotifyApi spotifyApi;

    static {
        spotifyApi = new SpotifyApi.Builder().setClientId(CLIENT_ID)
                .setClientSecret(CLIENT_SECRET).build();

        try {
            ClientCredentialsRequest clientCredentialsRequest = spotifyApi.clientCredentials().build();
            ClientCredentials clientCredentials = clientCredentialsRequest.execute();

            spotifyApi.setAccessToken(clientCredentials.getAccessToken());
        } catch (IOException | SpotifyWebApiException | ParseException e) {
            e.printStackTrace();
        }
    }

    // Regular expression to match a Spotify URL
    public enum SpotifyUrlType {
        TRACK, PLAYLIST
    }

    private static final String SPOTIFY_TRACK_URL_REGEX = "^https:\\/\\/(open|play)\\.spotify\\.com(\\/intl-[A-Za-z]{2})?\\/track\\/[A-Za-z0-9]+(\\?.*)?$";
    // Compiling the regular expression pattern
    private static final Pattern SPOTIFY_TRACK_URL_PATTERN = Pattern.compile(SPOTIFY_TRACK_URL_REGEX,
            Pattern.CASE_INSENSITIVE);
    // Regular expression to match a Spotify playlist URL
    private static final String SPOTIFY_PLAYLIST_URL_REGEX = "^https:\\/\\/(open|play)\\.spotify\\.com(\\/intl-[A-Za-z]{2})?\\/playlist\\/[A-Za-z0-9]+(\\?.*)?$";
    private static final Pattern SPOTIFY_PLAYLIST_URL_PATTERN = Pattern.compile(SPOTIFY_PLAYLIST_URL_REGEX,
            Pattern.CASE_INSENSITIVE);

    /**
     * Checks if the given string is a valid Spotify URL.
     *
     * @param url the string to check
     * @return the type of Spotify URL if the string is a valid Spotify URL, null
     *         otherwise
     */
    public static SpotifyUrlType validateSpotifyUrl(String url) {
        if (SPOTIFY_TRACK_URL_PATTERN.matcher(url).matches()) {
            return SpotifyUrlType.TRACK;
        } else if (SPOTIFY_PLAYLIST_URL_PATTERN.matcher(url).matches()) {
            return SpotifyUrlType.PLAYLIST;
        }
        return null; // Return null if no pattern matches
    }

    /**
     * Extracts the ID from a Spotify track URL.
     *
     * @param url the Spotify track URL
     * @return the track ID if the URL is valid, null otherwise
     */
    private static String extractTrackId(String url) {
        URI uri = URI.create(url);
        String path = uri.getPath();
        String[] parts = path.split("/");

        if (parts.length > 2) {
            String trackId = parts[parts.length - 1];

            return trackId;
        }

        return null;
    }

    /**
     * Extracts the ID from a Spotify playlist URL.
     *
     * @param url the Spotify playlist URL
     * @return the playlist ID if the URL is valid, null otherwise
     */
    public static String extractPlaylistId(String url) {
        URI uri = URI.create(url);
        String path = uri.getPath();
        String[] parts = path.split("/");

        if (parts.length > 2) {
            String playlistId = parts[parts.length - 1];

            return playlistId;
        }

        return null;
    }

    public static Track getTrack(String query) {
        String trackId = extractTrackId(query);

        try {
            String cachedTrack = Redis.connected ? Redis.jedis.get("spotify:" + trackId) : null;

            if (cachedTrack != null) {
                System.out.println("Using cached track info for " + trackId);

                return Utils.gson.fromJson(cachedTrack, Track.class);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {
            final Track track = spotifyApi.getTrack(trackId).build().execute();

            try {
                Redis.jedis.setex("spotify:" + trackId,
                        Integer.parseInt(YAMLConfig.config.get("cacheDuration").toString()), Utils.gson.toJson(track));
            } catch (Exception e) {
                e.printStackTrace();
            }

            return track;
        } catch (IOException | SpotifyWebApiException | ParseException e) {

            if (e instanceof UnauthorizedException) {
                try {
                    ClientCredentialsRequest clientCredentialsRequest = spotifyApi.clientCredentials().build();
                    ClientCredentials clientCredentials = clientCredentialsRequest.execute();

                    spotifyApi.setAccessToken(clientCredentials.getAccessToken());

                    final Track track = spotifyApi.getTrack(trackId).build().execute();

                    return track;
                } catch (IOException | SpotifyWebApiException | ParseException ex) {
                    ex.printStackTrace();
                }
            }

            e.printStackTrace();

            return null;
        }
    }

    public static Paging<PlaylistTrack> getPlaylist(String url) {
        String playlistId = extractPlaylistId(url);

        GetPlaylistsItemsRequest request = spotifyApi.getPlaylistsItems(playlistId).build();

        try {
            final Paging<PlaylistTrack> playlist = request.execute();

            return playlist;
        } catch (IOException | SpotifyWebApiException | ParseException e) {

            if (e instanceof UnauthorizedException) {
                try {
                    ClientCredentialsRequest clientCredentialsRequest = spotifyApi.clientCredentials().build();
                    ClientCredentials clientCredentials = clientCredentialsRequest.execute();

                    spotifyApi.setAccessToken(clientCredentials.getAccessToken());

                    final Paging<PlaylistTrack> playlist = request.execute();

                    return playlist;
                } catch (IOException | SpotifyWebApiException | ParseException ex) {
                    ex.printStackTrace();
                }
            }

            e.printStackTrace();

            return null;
        }
    }
}
