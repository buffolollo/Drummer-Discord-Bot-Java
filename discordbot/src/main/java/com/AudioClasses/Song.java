package com.AudioClasses;

import com.utils.SongType;

import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Song {
    private String title, thumbnail, id, url, channelName, streamUrl;
    private int duration;
    private long views, durationMS;
    private SongType.Types type;
    private Member member;

    public Song(SongData songData, MessageReceivedEvent message) {
        this.title = songData.getTitle();
        this.thumbnail = songData.getThumbnail();
        this.id = songData.getId();
        this.url = songData.getUrl();
        this.channelName = songData.getChannelName();
        this.duration = songData.getDuration();
        this.durationMS = songData.getDuration() * 1000;
        this.views = songData.getViews();
        this.type = songData.getType();
        this.member = message.getMember();
        this.streamUrl = songData.getStreamUrl();
    }

    public String getTitle() {
        return title;
    }

    public String getName() {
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

    public int getDuration() {
        return duration;
    }

    public long getViews() {
        return views;
    }

    public long getDurationMS() {
        return durationMS;
    }

    public SongType.Types getType() {
        return type;
    }

    public Member getRequested() {
        return member;
    }

    public String getStreamUrl() {
        return streamUrl;
    }

}
