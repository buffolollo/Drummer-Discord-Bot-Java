package com.utils;

import java.util.List;

import com.AudioClasses.SongData;
import com.github.kiulian.downloader.YoutubeDownloader;
import com.github.kiulian.downloader.downloader.request.RequestSearchResult;
import com.github.kiulian.downloader.downloader.request.RequestVideoInfo;
import com.github.kiulian.downloader.downloader.response.Response;
import com.github.kiulian.downloader.model.search.SearchResult;
import com.github.kiulian.downloader.model.search.SearchResultVideoDetails;
import com.github.kiulian.downloader.model.search.field.TypeField;
import com.github.kiulian.downloader.model.videos.VideoDetails;
import com.github.kiulian.downloader.model.videos.VideoInfo;
import com.github.kiulian.downloader.model.videos.formats.AudioFormat;
import com.github.kiulian.downloader.model.videos.quality.AudioQuality;

public class YoutubeUtils {
    private static YoutubeDownloader downloader = new YoutubeDownloader();

    public static VideoInfo getVideoInfo(String videoId) {
        RequestVideoInfo request = new RequestVideoInfo(videoId);

        Response<VideoInfo> response = downloader.getVideoInfo(request);

        return response.data();
    }

    public static String getURLStream(VideoInfo video) {
        List<AudioFormat> audioFormats = video.audioFormats();

        AudioFormat bestAudioFormat = audioFormats.get(0);

        for (AudioFormat format : audioFormats) {
            if (format.audioQuality().equals(AudioQuality.high)) {
                bestAudioFormat = format; // Find the format with the highest quality
                break;
            }
        }

        return bestAudioFormat.url();
    }

    public static VideoInfo searchSong(String query) {
        RequestSearchResult request = new RequestSearchResult(query)
                .type(TypeField.VIDEO);

        SearchResult result = downloader.search(request).data();

        List<SearchResultVideoDetails> videos = result.videos();

        if (videos.isEmpty()) {
            return null;
        }

        SearchResultVideoDetails video = videos.get(0);

        if (video == null) {
            return null;
        }

        VideoInfo videoInfo = getVideoInfo(video.videoId());

        return videoInfo;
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
