package com.AudioClasses;

import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Song extends SongData {
    private long durationMS;
    private Member member;

    public Song(SongData songData, MessageReceivedEvent message) {
        super(songData.getTitle(), songData.getThumbnail(), songData.getId(), songData.getUrl(),
                songData.getChannelName(), songData.getStreamUrl(),
                songData.getDuration(), songData.getViews(), songData.getType());

        this.durationMS = songData.getDuration() * 1000;
        this.member = message.getMember();
    }

    public long getDurationMS() {
        return durationMS;
    }

    public Member getRequested() {
        return member;
    }

}
