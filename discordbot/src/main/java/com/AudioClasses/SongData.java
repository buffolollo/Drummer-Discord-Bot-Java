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

    /**
     * True when direct googlevideo playback was rejected and this track should
     * be played through the yt-dlp pipe instead. Persisted in Redis with the
     * cached metadata so repeated plays skip the failing direct attempt.
     */
    private boolean pipeOnly;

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

    public void setQuery(String query) {
        this.query = query;
    }

    public boolean isPipeOnly() {
        return pipeOnly;
    }

    public void setPipeOnly(boolean pipeOnly) {
        this.pipeOnly = pipeOnly;
    }

    public void setStreamUrl(String streamUrl) {
        this.streamUrl = streamUrl;
    }

    /**
     * Stable identity used to detect duplicates in the Redis cache and in a
     * queue. Prefers the video id, falls back to the URL and finally to
     * title+duration so entries without an id (e.g. attachments) can still be
     * compared.
     *
     * @return a non-null key identifying this track
     */
    public String dedupeKey() {
        if (id != null && !id.isBlank()) {
            return "id:" + id;
        }

        if (url != null && !url.isBlank()) {
            return "url:" + url;
        }

        return "title:" + title + "|" + duration;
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
