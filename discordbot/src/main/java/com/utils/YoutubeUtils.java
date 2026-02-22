package com.utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.dv8tion.jda.api.JDA;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.exceptions.JedisException;
import com.AudioClasses.BaseSongData;
import com.AudioClasses.SongData;
import com.github.kiulian.downloader.YoutubeDownloader;
import com.github.kiulian.downloader.downloader.request.RequestSearchResult;
import com.github.kiulian.downloader.model.search.SearchResultVideoDetails;
import com.github.kiulian.downloader.model.search.field.TypeField;
import com.github.kiulian.downloader.model.videos.VideoDetails;
import com.github.kiulian.downloader.model.videos.VideoInfo;
import com.github.kiulian.downloader.model.videos.formats.AudioFormat;
import com.github.kiulian.downloader.model.videos.quality.AudioQuality;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.json.jackson2.JacksonFactory;
import com.google.api.services.youtube.YouTube;
import com.google.api.services.youtube.model.SearchListResponse;
import com.google.api.services.youtube.model.SearchResult;
import it.buffolollo.YouTubeSearcher;

public class YoutubeUtils {
    private static final Logger logger = LogManager.getLogger(YoutubeUtils.class);
    private static YouTubeSearcher searcher = new YouTubeSearcher(1);

    public static boolean youtubeRequestFinished = false;
    public static JDA jda;
    private static YouTube youtubeService;

    private static final String APPLICATION_NAME = "discord youtube searcher";
    private static final JacksonFactory JSON_FACTORY = JacksonFactory.getDefaultInstance();
    private static final String API_KEY = "REDACTED_YOUTUBE_API_KEY";

    private static final YoutubeDownloader downloader = new YoutubeDownloader();

    public static SongData getSongDataByVideoId(String videoId) {
        try {
            String cachedVideoInfo = Redis.connected ? Redis.jedis.get("youtube:" + videoId) : null;

            if (cachedVideoInfo != null) {
                logger.info("Using cached video info for " + videoId);

                return Utils.gson.fromJson(cachedVideoInfo, SongData.class);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        it.buffolollo.VideoDetails result = searcher.searchByVideoID(videoId);

        if (result == null) {
            return null;
        }

        SongData songData = getSongDataByVideoDetails(result);

        long expireSeconds = getExpireSeconds(songData.getStreamUrl());

        try {
            if (Redis.connected) {
                Redis.jedis.setex("youtube:" + videoId,
                        expireSeconds,
                        Utils.gson.toJson(songData));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return songData;
    }

    public static String getStreamUrlByUrl(String url) {
        try {
            String[] command = new String[] {
                    "./yt-dlp_linux",
                    "-f", "bestaudio", "--get-url", "-q", "--no-warnings",
                    url
            };

            logger.info("Executing command: " + String.join(" ", command));

            ProcessBuilder processBuilder = new ProcessBuilder(command);

            Process process = processBuilder.start();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            StringBuilder result = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                result.append(line).append("\n");
            }

            String streamUrl = result.toString().trim();

            logger.info("Stream URL: " + streamUrl);

            return streamUrl;
        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    public static SongData getSongDataByVideoDetails(it.buffolollo.VideoDetails details) {
        String title = details.getTitle();
        String thumbnail = details.getThumbnails()[(details.getThumbnails().length - 1)].getUrl();
        String id = details.getVideoID();
        String url = "https://www.youtube.com/watch?v=" + details.getVideoID();
        String channelName = details.getChannelName();
        int duration = (int) details.getDuration();
        long views = details.getViews();
        SongType.Types type = SongType.Types.YOUTUBE;

        String streamUrl = getStreamUrlByUrl(url);

        SongData sd = new SongData(
                title,
                thumbnail,
                id,
                url,
                channelName,
                streamUrl,
                duration, views, type);

        return sd;
    }

    public static String getURLStream(VideoInfo video) {
        List<AudioFormat> audioFormats = video.audioFormats();

        AudioFormat bestAudioFormat = audioFormats.get(0);

        for (AudioFormat format : audioFormats) {
            if (format.audioQuality().equals(AudioQuality.high)) {
                bestAudioFormat = format;

                break;
            }
        }

        return bestAudioFormat.url();
    }

    public static SongData searchSong(String query) {
        try {
            String cachedSong = Redis.connected ? Redis.jedis.get("youtube:" + query) : null;

            if (cachedSong != null) {
                SongData cachedSongData = Utils.gson.fromJson(cachedSong, SongData.class);

                logger.info("Using cached song info for " + query);

                String cachedSongIpAddress = getIpAddress(cachedSongData.getStreamUrl());

                String currentIpAddress = PublicIPFinder.ipAddress;

                if (!cachedSongIpAddress.equals(currentIpAddress)) {
                    Redis.jedis.del("youtube:" + query);
                    Redis.jedis.del("youtube:" + cachedSongData.getId());

                    return null;
                }

                return cachedSongData;
            }
        } catch (Exception e) {
            if (e instanceof JedisException) {
                logger.error("Failed to get cached song info for " + query, e);

                Redis.connect();

                return null;
            }

            e.printStackTrace();
        }

        try {
            ArrayList<it.buffolollo.VideoDetails> searchResults = searcher.searchByVideoName(query);

            if (searchResults.isEmpty()) {
                return null;
            }

            it.buffolollo.VideoDetails result = searchResults.get(0);

            if (result == null) {
                return null;
            }

            logger.info("Found song: " + result.getTitle() + " (" + result.getVideoID() + ")");

            SongData videoInfo = getSongDataByVideoDetails(result);

            long expireSeconds = getExpireSeconds(videoInfo.getStreamUrl());

            if (Redis.connected) {
                // save query (search terms)
                Redis.jedis.setex("youtube:" + query,
                        expireSeconds,
                        Utils.gson.toJson(videoInfo));

                // save video id
                Redis.jedis.setex("youtube:" + result.getVideoID(),
                        expireSeconds,
                        Utils.gson.toJson(videoInfo));
            }

            return videoInfo;
        } catch (Exception ee) {
            if (ee instanceof JedisException) {
                logger.error("Failed to search song for " + query, ee);

                Redis.connect();

                return null;
            }

            ee.printStackTrace();
        }

        return null;
    }

    public static List<BaseSongData> searchSongs(String query) {
        try {

            YouTube.Search.List request = youtubeService.search()
                    .list("snippet")
                    .setQ(query)
                    .setMaxResults(10L)
                    .setType("video")
                    .setKey(API_KEY);

            SearchListResponse response = request.execute();
            List<SearchResult> results = response.getItems();

            if (results.isEmpty()) {
                return Collections.emptyList();
            }

            List<BaseSongData> videoInfos = new ArrayList<>();

            for (SearchResult result : results) {
                String id = result.getId().getVideoId();

                String title = result.getSnippet().getTitle();
                String url = "https://www.youtube.com/watch?v=" + id;

                BaseSongData songData = new BaseSongData(title, url);

                videoInfos.add(songData);
            }

            return videoInfos;
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 403 && e.getDetails().getErrors().stream()
                    .anyMatch(error -> "quotaExceeded".equals(error.getReason()))) {

                RequestSearchResult request = new RequestSearchResult(query).type(TypeField.VIDEO);

                com.github.kiulian.downloader.model.search.SearchResult searchResult = downloader.search(request)
                        .data();

                List<SearchResultVideoDetails> results = searchResult.videos();

                if (results.isEmpty()) {
                    return Collections.emptyList();
                }

                List<BaseSongData> videoInfos = new ArrayList<>();

                for (SearchResultVideoDetails result : results) {
                    String id = result.videoId();

                    String title = result.title();
                    String url = "https://www.youtube.com/watch?v=" + id;

                    BaseSongData songData = new BaseSongData(title, url);

                    videoInfos.add(songData);
                }

                return videoInfos;
            } else {
                System.err.println("Error searching songs: " + e.getMessage());

                e.printStackTrace();
            }

            return Collections.emptyList();
        } catch (IOException e) {
            System.err.println("Error searching songs: " + e.getMessage());

            e.printStackTrace();

            return Collections.emptyList();
        }
    }

    public static void createService() throws GeneralSecurityException, IOException {
        youtubeService = new YouTube.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                JSON_FACTORY,
                null)
                .setApplicationName(APPLICATION_NAME)
                .build();
    }

    public static SongData createSongData(VideoInfo video) {
        VideoDetails info = video.details();

        String title = info.title();
        String thumbnail = info.thumbnails().get(info.thumbnails().size() - 1);
        String id = info.videoId();
        String url = "https://www.youtube.com/watch?v=" + info.videoId();
        String channelName = info.author();
        int duration = info.lengthSeconds();
        long views = info.viewCount();
        SongType.Types type = SongType.Types.YOUTUBE;

        String streamUrl = getURLStream(video);

        SongData sd = new SongData(
                title,
                thumbnail,
                id,
                url,
                channelName,
                streamUrl,
                duration, views, type);

        return sd;
    }

    private static String getIpAddress(String streamUrl) {
        Map<String, String> map = new HashMap<>();

        int questionMarkIndex = streamUrl.indexOf('?');
        if (questionMarkIndex == -1) {
            return null;
        }

        String queryString = streamUrl.substring(questionMarkIndex + 1);
        String[] params = queryString.split("&");

        for (String param : params) {
            String[] keyValue = param.split("=");
            if (keyValue.length == 2) {
                map.put(keyValue[0], keyValue[1]);
            }
        }

        return map.get("ip");
    }

    private static long getExpireSeconds(String streamUrl) {
        Map<String, String> map = new HashMap<>();

        String queryString = streamUrl.substring(streamUrl.indexOf('?') + 1);

        String[] params = queryString.split("&");

        for (String param : params) {
            String[] keyValue = param.split("=");
            if (keyValue.length == 2) {
                map.put(keyValue[0], keyValue[1]);
            }
        }

        if (map.containsKey("expire")) {
            String expire = map.get("expire");

            try {
                // Convert expire value to long (Unix timestamp)
                long expireTimestamp = Long.parseLong(expire);

                // Get the current Unix timestamp
                long currentTimestamp = Instant.now().getEpochSecond();

                // Calculate remaining time in seconds
                long remainingTime = expireTimestamp - currentTimestamp;

                if (remainingTime > 0) {
                    logger.info("Stream URL expires in " + remainingTime + " seconds");

                    // -1 second to be safe (just in case)
                    return remainingTime - 1;
                }

                logger.error("Stream URL has expired!");

                return 0;
            } catch (NumberFormatException e) {
                logger.error("Invalid expire value in URL: " + expire);
            }
        }

        logger.error("No expire value found in URL");

        return 0;
    }
}