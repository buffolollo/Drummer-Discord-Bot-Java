package com.AudioClasses;

import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Song extends SongData {
    private Member member;

    public Song(SongData songData, MessageReceivedEvent message) {
        super(songData.getTitle(), songData.getThumbnail(), songData.getId(), songData.getUrl(),
                songData.getChannelName(), songData.getStreamUrl(),
                songData.getDuration(), songData.getViews(), songData.getType(), songData.getQuery());

        setPipeOnly(songData.isPipeOnly());
        this.member = message.getMember();
    }

    public Member getRequested() {
        return member;
    }

}
