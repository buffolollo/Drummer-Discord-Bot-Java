package com.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.Jedis;
import org.apache.hc.core5.http.ParseException;

import se.michaelthelin.spotify.SpotifyApi;
import se.michaelthelin.spotify.SpotifyHttpManager;
import se.michaelthelin.spotify.exceptions.SpotifyWebApiException;
import se.michaelthelin.spotify.exceptions.detailed.UnauthorizedException;
import se.michaelthelin.spotify.model_objects.IPlaylistItem;
import se.michaelthelin.spotify.model_objects.credentials.ClientCredentials;
import se.michaelthelin.spotify.model_objects.specification.Paging;
import se.michaelthelin.spotify.model_objects.specification.PlaylistTrack;
import se.michaelthelin.spotify.model_objects.specification.Track;
import se.michaelthelin.spotify.requests.authorization.client_credentials.ClientCredentialsRequest;
import se.michaelthelin.spotify.requests.data.playlists.GetPlaylistsItemsRequest;

public class SpotifyUtils {
    private static final Logger logger = LogManager.getLogger(SpotifyUtils.class);

    private static final String CLIENT_ID = "5c306e71069d4ad7b72a2df69d057dd7";
    private static final String CLIENT_SECRET = "8dd68505be6a4cab9bb8bd2de21d9aac";
    private static SpotifyApi spotifyApi;

    /**
     * Socket/connect timeout for the Spotify API. Without these the Apache
     * client waits indefinitely and a stalled Spotify response pins the calling
     * thread for the lifetime of the bot.
     */
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int SOCKET_TIMEOUT_MS = 10_000;

    static {
        SpotifyHttpManager httpManager = new SpotifyHttpManager.Builder()
                .setConnectTimeout(CONNECT_TIMEOUT_MS)
                .setSocketTimeout(SOCKET_TIMEOUT_MS)
                .setConnectionRequestTimeout(CONNECT_TIMEOUT_MS)
                .build();

        spotifyApi = new SpotifyApi.Builder()
                .setClientId(CLIENT_ID)
                .setClientSecret(CLIENT_SECRET)
                .setHttpManager(httpManager)
                .build();
        refreshAccessToken();
    }

    private static void refreshAccessToken() {
        try {
            ClientCredentialsRequest clientCredentialsRequest = spotifyApi.clientCredentials().build();
            ClientCredentials clientCredentials = clientCredentialsRequest.execute();

            spotifyApi.setAccessToken(clientCredentials.getAccessToken());
        } catch (IOException | SpotifyWebApiException | ParseException e) {
            logger.error("Error refreshing Spotify access token: " + e.getMessage());
        }
    }

    private static boolean handleUnauthorizedException(Exception e) {
        if (e instanceof UnauthorizedException) {
            refreshAccessToken();

            return true;
        }
        return false;
    }

    private static final Gson spotifyGson = new GsonBuilder()
            .registerTypeAdapter(IPlaylistItem.class,
                    (JsonDeserializer<IPlaylistItem>) (json, typeOfT, context) -> context.deserialize(json,
                            Track.class))
            .create();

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

        try (Jedis currentJedis = Redis.getJedis()) {
            String cachedTrack = currentJedis != null ? currentJedis.get("spotify:" + trackId) : null;

            if (cachedTrack != null) {
                logger.info("Using cached track info for " + trackId);

                return Utils.gson.fromJson(cachedTrack, Track.class);
            }
        } catch (Exception e) {
            logger.error("Error fetching track from Redis cache: " + e.getMessage());
        }

        try {
            Track track = spotifyApi.getTrack(trackId).build().execute();

            logger.info("Found track {} from spotify", track.getName());

            addCacheToRedis("spotify:" + trackId, track);

            return track;
        } catch (IOException | SpotifyWebApiException | ParseException e) {
            if (handleUnauthorizedException(e)) {
                try {
                    Track track = spotifyApi.getTrack(trackId).build().execute();

                    addCacheToRedis("spotify:" + trackId, track);

                    return track;
                } catch (IOException | SpotifyWebApiException | ParseException ex) {
                    ex.printStackTrace();
                }
            }

            logger.error("Error fetching track from Spotify: " + e.getMessage());

            return null;
        }
    }

    public static List<PlaylistTrack> getPlaylist(String url) {
        String playlistId = extractPlaylistId(url);

        // 1. Controllo in cache
        try (Jedis currentJedis = Redis.getJedis()) {
            if (currentJedis != null) {
                String cachedPlaylist = currentJedis.get("spotify:" + playlistId);

                if (cachedPlaylist != null) {
                    logger.info("Using cached playlist info for " + playlistId);
                    JsonArray jsonArray = JsonParser.parseString(cachedPlaylist).getAsJsonArray();
                    List<PlaylistTrack> trackList = new ArrayList<>();

                    for (JsonElement jsonElement : jsonArray) {
                        trackList.add(spotifyGson.fromJson(jsonElement, PlaylistTrack.class));
                    }

                    return trackList;
                }
            }
        } catch (Exception e) {
            logger.error("Error fetching playlist from Redis cache: " + e.getMessage());
        }

        List<PlaylistTrack> trackList = new ArrayList<>();
        int offset = 0;
        int limit = 100;
        boolean hasNext = true;

        while (hasNext) {
            GetPlaylistsItemsRequest request = spotifyApi.getPlaylistsItems(playlistId)
                    .limit(limit)
                    .offset(offset)
                    .build();

            try {
                Paging<PlaylistTrack> playlist = request.execute();
                trackList.addAll(Arrays.asList(playlist.getItems()));

                if (playlist.getNext() == null) {
                    hasNext = false;
                } else {
                    offset += limit;
                }

            } catch (IOException | SpotifyWebApiException | ParseException e) {
                if (handleUnauthorizedException(e)) {
                    try {
                        Paging<PlaylistTrack> playlist = request.execute();
                        trackList.addAll(Arrays.asList(playlist.getItems()));

                        if (playlist.getNext() == null) {
                            hasNext = false;
                        } else {
                            offset += limit;
                        }
                    } catch (IOException | SpotifyWebApiException | ParseException ex) {
                        logger.error("Error fetching playlist from Spotify after retry: " + ex.getMessage());
                        break;
                    }
                } else {
                    logger.error("Error fetching playlist from Spotify: " + e.getMessage());
                    break;
                }
            }
        }

        if (!trackList.isEmpty()) {
            logger.info("Found playlist with {} tracks from Spotify", trackList.size());
            addCacheToRedis("spotify:" + playlistId, trackList);
            return trackList;
        }

        return null;
    }

    public static void addCacheToRedis(String key, Object value) {
        try (Jedis currentJedis = Redis.getJedis()) {
            if (currentJedis == null) {
                return;
            }

            int duration = Integer.parseInt(YAMLConfig.config.get("cacheDuration").toString());
            currentJedis.setex(key, duration, Utils.gson.toJson(value));

        } catch (Exception e) {
            logger.error("Error adding cache to Redis: " + e.getMessage());
        }
    }
}
