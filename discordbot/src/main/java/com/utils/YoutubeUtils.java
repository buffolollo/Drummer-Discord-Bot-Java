package com.utils;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import com.AudioClasses.BaseSongData;
import com.AudioClasses.SongData;
import com.github.kiulian.downloader.YoutubeDownloader;
import com.github.kiulian.downloader.downloader.request.RequestSearchResult;
import com.github.kiulian.downloader.downloader.request.RequestVideoInfo;
import com.github.kiulian.downloader.downloader.response.Response;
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
                System.out.println("Using cached video info for " + videoId);

                return Utils.gson.fromJson(cachedVideoInfo, SongData.class);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        RequestVideoInfo request = new RequestVideoInfo(videoId);

        Response<VideoInfo> response = downloader.getVideoInfo(request);

        if (response == null || response.data() == null) {
            System.out.println("Failed to get video info for " + videoId);

            return null;
        }

        SongData songData = createSongData(response.data());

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

    public static SongData getSongDataByVideoDetails(it.buffolollo.VideoDetails details) {
        String title = details.getTitle();
        String thumbnail = details.getThumbnails()[(details.getThumbnails().length - 1)].getUrl();
        String id = details.getVideoID();
        String url = "https://www.youtube.com/watch?v=" + details.getVideoID();
        String channelName = details.getChannelName();
        int duration = (int) details.getDuration();
        long views = details.getViews();
        SongType.Types type = SongType.Types.YOUTUBE;

        String streamUrl = details.getStreamURL();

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
                System.out.println("Using cached song info for " + query);

                return Utils.gson.fromJson(cachedSong, SongData.class);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {

            YouTube.Search.List request = youtubeService.search()
                    .list("snippet")
                    .setQ(query)
                    .setMaxResults(1L)
                    .setType("video")
                    .setKey(API_KEY);

            SearchListResponse response = request.execute();
            List<SearchResult> results = response.getItems();

            if (youtubeRequestFinished) {
                youtubeRequestFinished = false;

                EmbedBuilder eb = new EmbedBuilder();
                eb.setTitle("Youtube API request enabled");
                eb.setDescription("The bot has enabled the Youtube API request again");
                eb.setTimestamp(Instant.now());
                eb.setColor(0x006400);
                eb.setFooter("Youtube API request enabled", jda.getSelfUser().getAvatarUrl());

                TextChannel channel = jda.getTextChannelById("989248408856444988");

                if (channel != null) {
                    channel.sendMessageEmbeds(eb.build()).queue();
                }
            }

            if (results.isEmpty()) {
                return null;
            }

            SearchResult result = results.get(0);

            if (result == null) {
                return null;
            }

            String id = result.getId().getVideoId();

            SongData videoInfo = getSongDataByVideoId(id);

            if (videoInfo == null) {
                return null;
            }

            long expireSeconds = getExpireSeconds(videoInfo.getStreamUrl());

            try {
                if (Redis.connected) {
                    // save query
                    Redis.jedis.setex("youtube:" + query,
                            expireSeconds,
                            Utils.gson.toJson(videoInfo));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            return videoInfo;
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 403 && e.getDetails().getErrors().stream()
                    .anyMatch(error -> "quotaExceeded".equals(error.getReason()))) {

                if (!youtubeRequestFinished) {
                    youtubeRequestFinished = true;

                    EmbedBuilder eb = new EmbedBuilder();
                    eb.setTitle("Youtube API request finished");
                    eb.setDescription("The bot has finished the Youtube API request");
                    eb.setTimestamp(Instant.now());
                    eb.setColor(0xFF0000);
                    eb.setFooter("Youtube API request finished", jda.getSelfUser().getAvatarUrl());

                    TextChannel channel = jda.getTextChannelById("989248408856444988");

                    if (channel != null) {
                        channel.sendMessageEmbeds(eb.build()).queue();
                    }
                }

                try {
                    YouTubeSearcher searcher = new YouTubeSearcher(1);

                    ArrayList<it.buffolollo.VideoDetails> searchResults = searcher.searchByVideoName(query);

                    if (searchResults.isEmpty()) {
                        return null;
                    }

                    it.buffolollo.VideoDetails result = searchResults.get(0);

                    if (result == null) {
                        return null;
                    }

                    SongData videoInfo = getSongDataByVideoDetails(result);

                    long expireSeconds = getExpireSeconds(videoInfo.getStreamUrl());

                    if (Redis.connected) {
                        // save query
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
                    ee.printStackTrace();
                }

            } else {
                System.err.println("Error searching song: " + e.getMessage());

                e.printStackTrace();
            }

            return null;
        }

        catch (IOException e) {
            System.err.println("Error searching song: " + e.getMessage());

            e.printStackTrace();

            return null;
        }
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
                    return remainingTime - 10;
                } else {
                    System.out.println("Stream URL has expired!");

                    return 0;
                }
            } catch (NumberFormatException e) {
                System.out.println("Invalid expire value in URL: " + expire);
            }
        }

        System.out.println("Stream URL has no expire parameter!");

        return 0;
    }
}
