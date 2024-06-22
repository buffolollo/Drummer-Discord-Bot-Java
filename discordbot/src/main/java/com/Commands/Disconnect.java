package com.Commands;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Disconnect extends CommandExecutor {
    public Disconnect() {
        super.voice = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue == null) {
            AudioChannel channel = event.getMember().getVoiceState().getChannel();

            channel.getMembers().forEach(member -> {
                if (member.getUser().getId().equals(client.getSelfUser().getId())) {
                    member.getGuild().getAudioManager().closeAudioConnection();

                    event.getChannel().sendMessage("**Disconnected from voice channel :white_check_mark:**").queue();

                    return;
                }
            });

            event.getChannel().sendMessage("**I'm not connected to a voice channel :x:**").queue();
            return;
        } else {
            try {
                queue.getAudioHandler().destroy();

                event.getGuild().getAudioManager().closeAudioConnection();

                event.getChannel().sendMessage("**Disconnected from voice channel :white_check_mark:**").queue();
            } catch (Exception e) {
                System.out.println("An error occurred while trying to disconnect from the voice channel.");
            }

            Queues.removeQueue(event.getGuild().getId());
        }
    }
}