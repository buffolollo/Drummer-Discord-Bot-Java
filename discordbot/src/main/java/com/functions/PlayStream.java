package com.functions;

import java.io.IOException;

import com.AudioClasses.Queue;
import com.AudioClasses.Song;
import com.utils.MyAudioSendHandler;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.managers.AudioManager;

public class PlayStream {
    public static void playStream(JDA client, Queue queue, MessageReceivedEvent message) {
        AudioManager audioManager = message.getGuild().getAudioManager();

        AudioChannel channel = message.getMember().getVoiceState().getChannel();

        MyAudioSendHandler audioHandler = null;

        try {
            audioHandler = new MyAudioSendHandler(queue);

            audioManager.setSendingHandler(audioHandler);
        } catch (IOException e) {
            message.getChannel().sendMessage("An error occurred while trying to play the audio.").queue();

            e.printStackTrace();
        }

        audioManager.openAudioConnection(channel);

        Song song = queue.getCurrentSong();

        message.getChannel().sendMessage("Now playing: " + song.getTitle()).queue();

        queue.setAudioHandler(audioHandler);

        // audioHandler.onSongFinished(() -> {
        // message.getChannel().sendMessage("**Song has finished playing.**").queue();
        // });
    }
}
