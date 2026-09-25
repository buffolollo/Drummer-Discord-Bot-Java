package com.functions;

import java.io.IOException;

import com.AudioClasses.Queue;
import com.utils.MyAudioSendHandler;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.managers.AudioManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class PlayStream {
    private static final Logger logger = LogManager.getLogger(PlayStream.class);

    @SuppressWarnings("null")
    public static void playStream(JDA client, Queue queue, MessageReceivedEvent message) {
        try {
            AudioManager audioManager = message.getGuild().getAudioManager();

            AudioChannel channel = message.getMember().getVoiceState().getChannel();

            queue.setAudioChannel(channel);

            MyAudioSendHandler audioHandler = new MyAudioSendHandler(queue);

            audioManager.setSendingHandler(audioHandler);

            audioManager.openAudioConnection(channel);

            queue.setAudioHandler(audioHandler);
        } catch (IOException e) {
            message.getChannel().sendMessage("An error occurred while trying to play the audio.").queue();

            logger.error("Error while trying to play the audio: " + e.getMessage());
        }
    }
}
