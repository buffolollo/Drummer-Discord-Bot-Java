package com.AudioClasses;

import com.utils.SongType;
import com.utils.SongType.Types;
import java.util.Map;

public class SongData {
    private String title, thumbnail, id, url, channelName, streamUrl;
    private int duration;
    private long views;
    private SongType.Types type;

    public SongData(String title, String thumbnail, String id, String url, String channelName, String streamUrl,
            int duration,
            long views, Types type) {
        this.title = title;
        this.thumbnail = thumbnail;
        this.id = id;
        this.url = url;
        this.channelName = channelName;
        this.streamUrl = streamUrl;
        this.duration = duration;
        this.views = views;
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public String getThumbnail() {
        return thumbnail;
    }

    public String getId() {
        return id;
    }

    public String getUrl() {
        return url;
    }

    public String getChannelName() {
        return channelName;
    }

    public synchronized String getStreamUrl() {
        return streamUrl;
    }

    public int getDuration() {
        return duration;
    }

    public long getViews() {
        return views;
    }

    public SongType.Types getType() {
        return type;
    }

    public Map<String, Object> toMap() {
        return Map.of("title", title, "thumbnail", thumbnail, "id", id, "url", url, "channelName", channelName,
                "duration", duration, "views", views, "type", type.toString());
    }
}
