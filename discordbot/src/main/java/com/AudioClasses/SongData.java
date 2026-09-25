package com.AudioClasses;

import com.utils.SongType;
import com.utils.SongType.Types;
import java.util.Map;

public class SongData {
    private String title, thumbnail, id, url, channelName, streamUrl;
    private int duration;
    private long views, durationMS;
    private SongType.Types type;
    private String query;

    public SongData(String title, String thumbnail, String id, String url, String channelName, String streamUrl,
            int duration,
            long views, Types type, String query) {
        this.title = title;
        this.thumbnail = thumbnail;
        this.id = id;
        this.url = url;
        this.channelName = channelName;
        this.streamUrl = streamUrl;
        this.duration = duration;
        this.views = views;
        this.durationMS = duration * 1000;
        this.type = type;
        this.query = query;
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

    /**
     * Duration in seconds
     * 
     * @return duration in seconds
     */
    public int getDuration() {
        return duration;
    }

    /**
     * Duration in milliseconds
     * 
     * @return duration in milliseconds
     */
    public long getDurationMS() {
        return durationMS;
    }

    public long getViews() {
        return views;
    }

    public SongType.Types getType() {
        return type;
    }

    public String getQuery() {
        return query;
    }

    public void setStreamUrl(String streamUrl) {
        this.streamUrl = streamUrl;
    }

    public Map<String, Object> toMap() {
        return Map.of("title", title, "thumbnail", thumbnail, "id", id, "url", url, "channelName", channelName,
                "streamUrl", streamUrl,
                "duration", duration, "views", views, "type", type.toString());
    }

    public String toString() {
        return "Title: " + title + "\nThumbnail: " + thumbnail + "\nID: " + id + "\nURL: " + url + "\nChannel Name: "
                + channelName + "\nStream URL: " + streamUrl + "\nDuration: " + duration + "\nViews: " + views
                + "\nType: " + type;
    }
}
