package com.utils;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.google.gson.Gson;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.managers.AudioManager;

public class Utils {
    public static Gson gson = new Gson();

    public static String formatDuration(int durationInSeconds) {
        int hours = durationInSeconds / 3600;
        int remainingSeconds = durationInSeconds % 3600;
        int minutes = remainingSeconds / 60;
        int seconds = remainingSeconds % 60;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%02d:%02d", minutes, seconds);
        }
    }

    @SuppressWarnings("null")
    public static void createVoiceConnection(MessageReceivedEvent message) {
        AudioManager audioManager = message.getGuild().getAudioManager();

        AudioChannel channel = message.getMember().getVoiceState().getChannel();

        audioManager.openAudioConnection(channel);
    }

    public static boolean checkQueue(MessageReceivedEvent message) {
        AudioManager audioManager = message.getGuild().getAudioManager();

        if (!audioManager.isConnected()) {
            return false;
        }

        Queue queue = Queues.getQueue(message.getGuild().getId());

        if (queue == null) {
            return false;
        }

        if (queue.getSongs().isEmpty()) {
            return false;
        }

        return true;
    }

    public static boolean checkVoiceChannel(MessageReceivedEvent message) {
        AudioManager audioManager = message.getGuild().getAudioManager();

        return audioManager.isConnected();
    }
}
