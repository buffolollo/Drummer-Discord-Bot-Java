package com.utils;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
import com.google.gson.Gson;

public class YoutubeUtils {
    private static final String APPLICATION_NAME = "discord youtube searcher";
    private static final JacksonFactory JSON_FACTORY = JacksonFactory.getDefaultInstance();
    private static final String API_KEY = "REDACTED_YOUTUBE_API_KEY";

    private static final YoutubeDownloader downloader = new YoutubeDownloader();

    public static SongData getSongDataByVideoId(String videoId) {
        String cachedVideoInfo = Redis.jedis.get("youtube:" + videoId);

        if (cachedVideoInfo != null) {
            System.out.println("Using cached video info for " + videoId);

            return Utils.gson.fromJson(cachedVideoInfo, SongData.class);
        }

        RequestVideoInfo request = new RequestVideoInfo(videoId);

        Response<VideoInfo> response = downloader.getVideoInfo(request);

        if (response == null || response.data() == null) {
            return null;
        }

        SongData songData = createSongData(response.data());

        Redis.jedis.setex("youtube:" + videoId, 36000, Utils.gson.toJson(songData));

        return songData;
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
        String cachedSong = Redis.jedis.get("youtube:" + query);

        if (cachedSong != null) {
            System.out.println("Using cached song info for " + query);

            return Utils.gson.fromJson(cachedSong, SongData.class);
        }

        try {
            YouTube youtubeService = getService();

            YouTube.Search.List request = youtubeService.search()
                    .list("snippet")
                    .setQ(query)
                    .setMaxResults(1L)
                    .setType("video")
                    .setKey(API_KEY);

            SearchListResponse response = request.execute();
            List<SearchResult> results = response.getItems();

            if (results.isEmpty()) {
                return null;
            }

            SearchResult result = results.get(0);

            if (result == null) {
                return null;
            }

            String id = result.getId().getVideoId();

            SongData videoInfo = getSongDataByVideoId(id);

            Redis.jedis.setex("youtube:" + query, 36000, Utils.gson.toJson(videoInfo));

            return videoInfo;
        } catch (GoogleJsonResponseException e) {
            if (e.getStatusCode() == 403 && e.getDetails().getErrors().stream()
                    .anyMatch(error -> "quotaExceeded".equals(error.getReason()))) {

                RequestSearchResult request = new RequestSearchResult(query).type(TypeField.VIDEO);

                com.github.kiulian.downloader.model.search.SearchResult searchResult = downloader.search(request)
                        .data();

                List<SearchResultVideoDetails> results = searchResult.videos();

                if (results.isEmpty()) {
                    return null;
                }

                SearchResultVideoDetails result = results.get(0);

                if (result == null) {
                    return null;
                }

                String id = result.videoId();

                SongData videoInfo = getSongDataByVideoId(id);

                return videoInfo;
            } else {
                System.err.println("Error searching song: " + e.getMessage());

                e.printStackTrace();
            }
            return null;
        }

        catch (IOException | GeneralSecurityException e) {
            System.err.println("Error searching song: " + e.getMessage());

            e.printStackTrace();

            return null;
        }
    }

    public static List<BaseSongData> searchSongs(String query) {
        try {
            YouTube youtubeService = getService();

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
        } catch (IOException | GeneralSecurityException e) {
            System.err.println("Error searching songs: " + e.getMessage());

            e.printStackTrace();

            return Collections.emptyList();
        }
    }

    private static YouTube getService() throws GeneralSecurityException, IOException {
        return new YouTube.Builder(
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
}
