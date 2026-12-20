package com.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.dv8tion.jda.api.JDA;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;
import com.AudioClasses.BaseSongData;
import com.AudioClasses.SongData;
import com.audio.ProcessRunner;
import com.github.kiulian.downloader.YoutubeDownloader;
import com.github.kiulian.downloader.downloader.request.RequestSearchResult;
import com.github.kiulian.downloader.model.search.SearchResultVideoDetails;
import com.github.kiulian.downloader.model.search.field.TypeField;
import com.github.kiulian.downloader.model.videos.VideoInfo;
import com.github.kiulian.downloader.model.videos.formats.AudioFormat;
import com.github.kiulian.downloader.model.videos.quality.AudioQuality;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpRequest;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtube.model.SearchListResponse;
import com.google.api.services.youtube.model.SearchResult;
import it.buffolollo.YouTubeSearcher;

public class YoutubeUtils {
    private static final Logger logger = LogManager.getLogger(YoutubeUtils.class);
    private static YouTubeSearcher searcher = null;

    public static boolean youtubeRequestFinished = false;
    public static JDA jda;
    private static YouTube youtubeService;

    private static final String APPLICATION_NAME = "discord youtube searcher";
    private static final JacksonFactory JSON_FACTORY = JacksonFactory.getDefaultInstance();
    private static final String API_KEY = getEnvRequired("YOUTUBE_API_KEY");

    private static final YoutubeDownloader downloader = new YoutubeDownloader();

    private static String getEnvRequired(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required environment variable '" + key + "' is not set");
        }
        return value;
    }

    /** HTTP timeouts for the YouTube Data API; the default client never gives up. */
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 10_000;

    public static SongData getSongDataByUrl(String url) {
        String videoId = Urls.extractVideoId(url);

        try (Jedis currentJedis = Redis.getJedis()) {
            String cachedVideoInfo = currentJedis != null ? currentJedis.get("youtube:" + videoId) : null;

            if (cachedVideoInfo != null) {
                logger.info("Using cached video info for " + videoId);
                return Utils.gson.fromJson(cachedVideoInfo, SongData.class);
            }
        } catch (Exception e) {
            logger.error("Error reading cache for " + videoId, e);
        }

        List<String> command = ytDlpCommand("251/140/bestaudio/best", "--dump-json", url);

        logger.info("Executing yt-dlp dump-json per ID: " + videoId);

        try {
            // bounded: a stalled yt-dlp must never hang the calling thread.
            // Extraction fails intermittently (HTTP 403/429, bot checks), so
            // retry a few times before reporting "no results" to the user.
            String jsonOutput = null;

            for (int attempt = 1; attempt <= 3; attempt++) {
                jsonOutput = ProcessRunner.output(command, ProcessRunner.DEFAULT_TIMEOUT_MS);

                if (jsonOutput != null && !jsonOutput.isBlank()) {
                    break;
                }

                if (attempt < 3) {
                    logger.warn("yt-dlp dump-json failed for " + videoId + " (attempt " + attempt
                            + "/3), retrying...");

                    if (!sleepBeforeRetry(attempt * 1_000L)) {
                        return null;
                    }
                }
            }

            if (jsonOutput == null) {
                jsonOutput = "";
            }

            if (jsonOutput.isEmpty()) {
                logger.error("Nessun output json da yt-dlp per il video: " + videoId);
                return null;
            }

            com.google.gson.JsonObject jsonObject = com.google.gson.JsonParser.parseString(jsonOutput)
                    .getAsJsonObject();

            String title = jsonObject.has("title") && !jsonObject.get("title").isJsonNull()
                    ? jsonObject.get("title").getAsString()
                    : "Unknown Title";
            String thumbnail = jsonObject.has("thumbnail") && !jsonObject.get("thumbnail").isJsonNull()
                    ? jsonObject.get("thumbnail").getAsString()
                    : "";
            String channelName = jsonObject.has("uploader") && !jsonObject.get("uploader").isJsonNull()
                    ? jsonObject.get("uploader").getAsString()
                    : "Unknown Channel";
            int duration = jsonObject.has("duration") && !jsonObject.get("duration").isJsonNull()
                    ? jsonObject.get("duration").getAsInt()
                    : 0;
            long views = jsonObject.has("view_count") && !jsonObject.get("view_count").isJsonNull()
                    ? jsonObject.get("view_count").getAsLong()
                    : 0;

            String streamUrl = jsonObject.has("url") && !jsonObject.get("url").isJsonNull()
                    ? jsonObject.get("url").getAsString()
                    : null;

            if (streamUrl != null) {
                SongData songData = new SongData(title, thumbnail, videoId, url, channelName, streamUrl, duration,
                        views,
                        SongType.Types.YOUTUBE, url);

                long expireSeconds = getExpireSeconds(streamUrl);

                if (Redis.connected && expireSeconds > 0) {
                    try (Jedis currentJedis = Redis.getJedis()) {
                        if (currentJedis != null) {
                            currentJedis.setex("youtube:" + videoId, expireSeconds, Utils.gson.toJson(songData));
                        }
                    } catch (Exception e) {
                        logger.error("Error saving to cache for " + videoId, e);
                    }
                }

                return songData;
            } else {
                logger.error("Fallita estrazione stream URL dal JSON yt-dlp per: " + videoId);
                return null;
            }

            //
        } catch (Exception e) {
            logger.error("Errore fatale ottenendo SongData via yt-dlp per " + videoId, e);
            return null;
        }
    }

    /**
     * Builds a yt-dlp command with the options shared by every YouTube extraction.
     *
     * <p>
     * Two environment-dependent switches, both verified locally against
     * yt-dlp 2026.12.x:
     * <ul>
     * <li>{@code --js-runtimes node} whenever a {@code node} executable is on
     *     PATH. Without a JS runtime yt-dlp can only use the visionos player
     *     client, whose formats are SABR/PO-token URLs that googlevideo
     *     answers with HTTP 403 to plain HTTP clients (and which intermittently
     *     fail with "Sign in to confirm you're not a bot"). With Node it solves
     *     the JS challenges and downloads the same videos fine. Deliberately
     *     no forced {@code player_client}: forcing android_vr makes
     *     {@code -f 251/140/bestaudio} match nothing ("Requested format is not
     *     available") and breaks every song.</li>
     * <li>{@code --cookies <file>} when {@code YTDLP_COOKIES} points at an
     *     existing Netscape cookies file, or a {@code cookies.txt} sits in the
     *     working directory. An authenticated session is what YouTube's bot
     *     check asks for; export one from a browser logged into YouTube.</li>
     * </ul>
     *
     * @param format yt-dlp format selector passed with {@code -f}
     * @param args   command-specific options and the target URL, appended last
     * @return the full yt-dlp command
     */
    private static List<String> ytDlpCommand(String format, String... args) {
        List<String> command = new ArrayList<>(List.of(
                "./yt-dlp_linux",
                "--no-playlist",
                "-f", format));

        if (findOnPath("node") || findOnPath("nodejs")) {
            command.add("--js-runtimes");
            command.add("node");
        }

        Collections.addAll(command, "-q", "--no-warnings");

        String cookies = System.getenv("YTDLP_COOKIES");

        if (cookies != null && !cookies.isBlank() && Files.exists(Path.of(cookies))) {
            command.add("--cookies");
            command.add(cookies);
        } else if (Files.exists(Path.of("cookies.txt"))) {
            command.add("--cookies");
            command.add("./cookies.txt");
        }

        Collections.addAll(command, args);

        return command;
    }

    /**
     * @return true if an executable with the given name is on PATH
     */
    private static boolean findOnPath(String executable) {
        String path = System.getenv("PATH");

        if (path == null) {
            return false;
        }

        for (String dir : path.split(java.io.File.pathSeparator)) {
            if (!dir.isBlank() && Files.isExecutable(Path.of(dir, executable))) {
                return true;
            }
        }

        return false;
    }

    /**
     * Builds a yt-dlp command that downloads the audio to stdout ({@code -o -})
     * for piping straight into FFmpeg.
     *
     * <p>
     * Piping avoids handing FFmpeg a minted googlevideo URL: those URLs
     * intermittently need a PO token / SABR handshake that plain HTTP clients
     * do not perform, so FFmpeg gets 403 Forbidden even though yt-dlp itself
     * downloads the very same video fine (verified locally with
     * yt-dlp 2026.12.12). When yt-dlp owns the download it handles its own
     * retries, cookies and JS challenges itself, and FFmpeg only demuxes.
     *
     * <p>
     * The format selector deliberately stops at {@code bestaudio} (no
     * {@code /best} fallback): the muxed {@code best} format is usually MP4
     * whose moov atom sits at the end of the file, which a non-seekable pipe
     * cannot read. Audio-only WebM/M4A formats stream fine through a pipe.
     *
     * @param url the watch/page URL
     * @return the full yt-dlp download-to-stdout command
     */
    public static List<String> ytDlpDownloadCommand(String url) {
        return ytDlpCommand("251/140/bestaudio", "-o", "-", url);
    }

    /**
     * Rewrites the Redis cache entries for a song with its current (fresh)
     * stream URL. Only call this once the URL has proven playable (see
     * {@code PlayStream.onTrackStart}); caching at fetch/search time used to
     * leave dead 403 URLs in the cache for the next play of the same song.
     * No-op without Redis or when the URL has no usable expiry.
     *
     * @param song song carrying the proven stream URL (its query and id are the cache keys)
     */
    public static void updateCachedStreamUrl(SongData song) {
        if (song == null || !Redis.connected || song.getStreamUrl() == null || song.getStreamUrl().isBlank()) {
            return;
        }

        long expireSeconds = getExpireSeconds(song.getStreamUrl());

        if (expireSeconds <= 0) {
            return;
        }

        SongData copy = new SongData(song.getTitle(), song.getThumbnail(), song.getId(), song.getUrl(),
                song.getChannelName(), song.getStreamUrl(), song.getDuration(), song.getViews(), song.getType(),
                song.getQuery());
        copy.setPipeOnly(song.isPipeOnly());

        try (Jedis currentJedis = Redis.getJedis()) {
            if (currentJedis == null) {
                return;
            }

            String json = Utils.gson.toJson(copy);

            if (copy.getId() != null && !copy.getId().isBlank()) {
                currentJedis.setex("youtube:" + copy.getId(), expireSeconds, json);
            }

            if (copy.getQuery() != null && !copy.getQuery().isBlank()) {
                currentJedis.setex("youtube:" + copy.getQuery(), expireSeconds, json);
            }
        } catch (Exception e) {
            logger.error("Error updating cached stream URL for " + song.getTitle(), e);
        }
    }

    /**
     * Keeps a song's metadata in the Redis cache but marks it as pipe-only
     * after its direct stream URL was rejected (typically HTTP 403 from
     * googlevideo). The dead stream URL is cleared and the next play goes
     * straight to the yt-dlp pipe instead of re-extracting metadata and trying
     * the rejected direct URL again.
     *
     * @param song the song whose direct URL failed
     */
    public static void markCachedSongForPipe(SongData song) {
        if (song == null || !Redis.connected) {
            return;
        }

        long ttlSeconds = Config.CACHE_DURATION;

        if (ttlSeconds <= 0) {
            return;
        }

        SongData copy = new SongData(song.getTitle(), song.getThumbnail(), song.getId(), song.getUrl(),
                song.getChannelName(), null, song.getDuration(), song.getViews(), song.getType(),
                song.getQuery());
        copy.setPipeOnly(true);

        try (Jedis currentJedis = Redis.getJedis()) {
            if (currentJedis == null) {
                return;
            }

            String json = Utils.gson.toJson(copy);

            if (copy.getId() != null && !copy.getId().isBlank()) {
                currentJedis.setex("youtube:" + copy.getId(), ttlSeconds, json);
            }

            if (copy.getQuery() != null && !copy.getQuery().isBlank()) {
                currentJedis.setex("youtube:" + copy.getQuery(), ttlSeconds, json);
            }
        } catch (Exception e) {
            logger.error("Error marking cached song for pipe playback " + song.getTitle(), e);
        }
    }

    /**
     * Deletes a song's Redis cache entries (by id and by query).
     *
     * <p>
     * Called when playback gave up on a track after every retry, so the dead
     * stream URL that search-time caching stored is not served again on the
     * next play of the same song. Metadata is re-extracted next time instead.
     *
     * @param song the song whose cache entries should be removed
     */
    public static void evictCachedSong(SongData song) {
        if (song == null || !Redis.connected) {
            return;
        }

        try (Jedis currentJedis = Redis.getJedis()) {
            if (currentJedis == null) {
                return;
            }

            if (song.getId() != null && !song.getId().isBlank()) {
                currentJedis.del("youtube:" + song.getId());
            }

            if (song.getQuery() != null && !song.getQuery().isBlank()) {
                currentJedis.del("youtube:" + song.getQuery());
            }
        } catch (Exception e) {
            logger.error("Error evicting cached song " + song.getTitle(), e);
        }
    }

    /**
     * Sleeps between yt-dlp extraction retries. Runs on the IO pool, never on
     * a gateway/audio thread.
     *
     * @param ms delay in milliseconds
     * @return false if interrupted (interrupt flag restored, caller should abort)
     */
    private static boolean sleepBeforeRetry(long ms) {
        try {
            Thread.sleep(ms);

            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            return false;
        }
    }

    /**
     * Mints a fresh direct stream URL for a YouTube video.
     *
     * <p>
     * Bounded by {@link ProcessRunner#DEFAULT_TIMEOUT_MS}; the child is killed
     * and reaped on timeout so a stuck yt-dlp cannot leak a process or block a
     * playback thread.
     *
     * @param url the watch URL
     * @return the direct audio URL, or null on failure
     */
    public static String getStreamUrlByUrl(String url) {
        List<String> command = ytDlpCommand("251/140/bestaudio/best", "--print", "url", url);

        logger.info("Executing command: " + String.join(" ", command));

        String streamUrl = ProcessRunner.firstLine(command, ProcessRunner.DEFAULT_TIMEOUT_MS);

        if (streamUrl == null || streamUrl.isEmpty()) {
            logger.error("Failed to extract stream URL via yt-dlp for " + url);

            return null;
        }

        logger.info("Stream URL fetched successfully.");

        return streamUrl;
    }

    public static SongData getSongDataByVideoDetails(it.buffolollo.VideoDetails details) {
        return getSongDataByVideoDetails(details, null);
    }

    /**
     * Same as {@link #getSongDataByVideoDetails(it.buffolollo.VideoDetails)},
     * recording the search query that resolved the track so cache updates and
     * evictions also target the {@code youtube:<query>} entry.
     *
     * @param details video metadata
     * @param query   the original search query, or null to fall back to the URL
     * @return the song metadata
     */
    private static SongData getSongDataByVideoDetails(it.buffolollo.VideoDetails details, String query) {
        String title = details.getTitle();

        String thumbnail = "";
        it.buffolollo.Thumbnail[] thumbs = details.getThumbnails();
        if (thumbs != null && thumbs.length > 0) {
            thumbnail = thumbs[thumbs.length - 1].getUrl();
        }

        String id = details.getVideoID();
        String url = "https://www.youtube.com/watch?v=" + id;
        String channelName = details.getChannelName();
        int duration = (int) details.getDuration();
        long views = details.getViews();
        SongType.Types type = SongType.Types.YOUTUBE;

        String streamUrl = getStreamUrlByUrl(url);

        return new SongData(title, thumbnail, id, url, channelName, streamUrl, duration, views, type,
                query != null && !query.isBlank() ? query : url);
    }

    public static String getURLStream(VideoInfo video) {
        List<AudioFormat> audioFormats = video.audioFormats();
        if (audioFormats.isEmpty())
            return null;

        AudioFormat bestAudioFormat = audioFormats.get(0);
        for (AudioFormat format : audioFormats) {
            if (format.audioQuality() == AudioQuality.high) {
                bestAudioFormat = format;
                break;
            }
        }
        return bestAudioFormat.url();
    }

    public static SongData searchSong(String query) {
        try (Jedis currentJedis = Redis.getJedis()) {
            if (Redis.connected && currentJedis != null) {
                String cachedSong = currentJedis.get("youtube:" + query);

                if (cachedSong != null) {
                    SongData cachedSongData = Utils.gson.fromJson(cachedSong, SongData.class);
                    // Older cache entries stored the watch URL as query; keep
                    // the current search key so cache updates/evictions also
                    // reach youtube:<query>.
                    cachedSongData.setQuery(query);
                    String cachedSongIpAddress = getIpAddress(cachedSongData.getStreamUrl());
                    String currentIpAddress = PublicIPFinder.ipAddress;

                    /*
                     * questo blocco di codice mi serve perchè quando lavoro il locale con il bot di
                     * test
                     * e riproduco delle canzoni, l'ip di youtube risulta quello del mio wifi a casa
                     * quando accendo il bot sulla macchina server con l'altro ip la riproduzione
                     * fallisce.
                     */
                    if (cachedSongIpAddress != null && cachedSongIpAddress.equals(currentIpAddress)) {
                        logger.info("Using cached song info for " + query);
                        return cachedSongData;
                    } else {
                        currentJedis.del("youtube:" + query);
                        currentJedis.del("youtube:" + cachedSongData.getId());
                        logger.info("IP changed. Invalidated cache for " + query);
                    }
                }
            }
        } catch (JedisException e) {
            logger.error("Failed to get cached song info for " + query, e);
            Redis.connect();
        } catch (Exception e) {
            logger.error("Unexpected error reading cache for " + query, e);
        }

        try {
            ArrayList<it.buffolollo.VideoDetails> searchResults = searcher.searchByVideoName(query);

            if (searchResults == null || searchResults.isEmpty() || searchResults.get(0) == null) {
                return null;
            }

            it.buffolollo.VideoDetails result = searchResults.get(0);
            logger.info("Found song: " + result.getTitle() + " (" + result.getVideoID() + ")");

            SongData videoInfo = getSongDataByVideoDetails(result, query);
            long expireSeconds = getExpireSeconds(videoInfo.getStreamUrl());

            if (Redis.connected && expireSeconds > 0) {
                try (Jedis currentJedis = Redis.getJedis()) {
                    if (currentJedis != null) {
                        String jsonVideoInfo = Utils.gson.toJson(videoInfo);
                        currentJedis.setex("youtube:" + query, expireSeconds, jsonVideoInfo);
                        currentJedis.setex("youtube:" + result.getVideoID(), expireSeconds, jsonVideoInfo);
                    }
                } catch (Exception e) {
                    logger.error("Error saving cache for query: " + query, e);
                }
            }

            return videoInfo;
        } catch (JedisException ee) {
            logger.error("Redis error while saving song cache for " + query, ee);
            Redis.connect();
        } catch (Exception ee) {
            logger.error("Failed to search song for " + query, ee);
        }

        return null;
    }

    public static List<BaseSongData> searchSongs(String query) {
        try {
            // the service is created lazily in createService(); without it the
            // Data API path would fail with an NPE instead of falling back
            if (youtubeService == null) {
                createService();
            }

            YouTube.Search.List request = youtubeService.search()
                    .list("snippet")
                    .setQ(query)
                    .setMaxResults(10L)
                    .setType("video")
                    .setKey(API_KEY);

            // bounded: without these the HTTP client waits forever.
            // YouTube.Search.List has no timeout setters of its own, so the
            // underlying HttpRequest returned by buildHttpRequest() is used.
            HttpRequest httpRequest = request.buildHttpRequest();
            httpRequest.setConnectTimeout(CONNECT_TIMEOUT_MS);
            httpRequest.setReadTimeout(READ_TIMEOUT_MS);

            SearchListResponse response = request.execute();
            List<SearchResult> results = response.getItems();

            // the API may legitimately return no "items" array
            if (results == null || results.isEmpty()) {
                return Collections.emptyList();
            }

            List<BaseSongData> videoInfos = new ArrayList<>();
            for (SearchResult result : results) {
                String id = result.getId().getVideoId();
                videoInfos
                        .add(new BaseSongData(result.getSnippet().getTitle(), "https://www.youtube.com/watch?v=" + id));
            }

            return videoInfos;
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 403 && e.getDetails().getErrors().stream()
                    .anyMatch(error -> "quotaExceeded".equals(error.getReason()))) {

                logger.warn("YouTube API Quota Exceeded. Falling back to scraper.");
                RequestSearchResult request = new RequestSearchResult(query).type(TypeField.VIDEO);
                com.github.kiulian.downloader.model.search.SearchResult searchResult = downloader.search(request)
                        .data();
                List<SearchResultVideoDetails> results = searchResult.videos();

                if (results.isEmpty()) {
                    return Collections.emptyList();
                }

                List<BaseSongData> videoInfos = new ArrayList<>();
                for (SearchResultVideoDetails result : results) {
                    videoInfos.add(
                            new BaseSongData(result.title(), "https://www.youtube.com/watch?v=" + result.videoId()));
                }

                return videoInfos;
            } else {
                logger.error("Error searching songs via API", e);
            }
        } catch (IOException e) {
            logger.error("Network Error searching songs", e);
        } catch (Exception e) {
            // e.g. the lazy createService() failed: never break the !search command
            logger.error("Failed to search songs for " + query, e);
        }
        return Collections.emptyList();
    }

    public static void createService() throws GeneralSecurityException, IOException {
        searcher = new YouTubeSearcher(1);

        youtubeService = new YouTube.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                JSON_FACTORY,
                null)
                .setApplicationName(APPLICATION_NAME)
                .build();
    }

    // public static SongData createSongData(VideoInfo video) {
    // VideoDetails info = video.details();
    // String title = info.title();

    // String thumbnail = "";
    // if (info.thumbnails() != null && !info.thumbnails().isEmpty()) {
    // thumbnail = info.thumbnails().get(info.thumbnails().size() - 1);
    // }

    // String id = info.videoId();
    // String url = "https://www.youtube.com/watch?v=" + id;
    // String channelName = info.author();
    // int duration = info.lengthSeconds();
    // long views = info.viewCount();
    // SongType.Types type = SongType.Types.YOUTUBE;
    // String streamUrl = getURLStream(video);

    // return new SongData(title, thumbnail, id, url, channelName, streamUrl,
    // duration, views, type, query);
    // }

    private static String getUrlParameter(String url, String paramName) {
        if (url == null || !url.contains("?")) {
            return null;
        }

        String searchString = paramName + "=";
        int startIndex = url.indexOf(searchString);

        if (startIndex == -1) {
            return null;
        }

        startIndex += searchString.length();
        int endIndex = url.indexOf('&', startIndex);

        if (endIndex == -1) {
            endIndex = url.length();
        }

        return url.substring(startIndex, endIndex);
    }

    private static String getIpAddress(String streamUrl) {
        return getUrlParameter(streamUrl, "ip");
    }

    /**
     * Checks whether a stream URL carries an {@code expire} query parameter
     * that is already in the past. URLs without an expiry parameter (for
     * example SoundCloud or local files) are treated as usable.
     *
     * @param streamUrl the stream URL to inspect
     * @return true if the URL is missing or its signature has expired
     */
    public static boolean isStreamUrlExpired(String streamUrl) {
        if (streamUrl == null || streamUrl.isBlank()) {
            return true;
        }

        String expireStr = getUrlParameter(streamUrl, "expire");

        if (expireStr == null) {
            return false;
        }

        try {
            long expireTimestamp = Long.parseLong(expireStr);
            return expireTimestamp <= Instant.now().getEpochSecond();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static long getExpireSeconds(String streamUrl) {
        String expireStr = getUrlParameter(streamUrl, "expire");

        if (expireStr != null) {
            try {
                long expireTimestamp = Long.parseLong(expireStr);
                long currentTimestamp = Instant.now().getEpochSecond();
                long remainingTime = expireTimestamp - currentTimestamp;

                if (remainingTime > 0) {
                    logger.info("Stream URL expires in " + remainingTime + " seconds");
                    return remainingTime - 1;
                } else {
                    logger.error("Stream URL has already expired!");
                    return 0;
                }
            } catch (NumberFormatException e) {
                logger.error("Invalid expire value in URL: " + expireStr);
            }
        } else {
            logger.error("No expire value found in URL");
        }
        return 0;
    }
}