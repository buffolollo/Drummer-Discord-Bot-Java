package com.Events;

import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.managers.AudioManager;

public class VoiceStateListener extends ListenerAdapter {

    public void onGuildVoiceUpdate(GuildVoiceUpdateEvent event) {
        if (event.getMember().getUser().equals(event.getJDA().getSelfUser())) {
            AudioManager audioManager = event.getGuild().getAudioManager();
            if (audioManager.isConnected() && audioManager.getSendingHandler() != null) {
                System.out.println("Bot started playing audio in voice channel");
            }
        }
    }
}
