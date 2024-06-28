package com.Commands;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.functions.Resmessage;
import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Disconnect extends CommandExecutor {
    public Disconnect() {
        super.voice = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue == null) {
            Member bot = event.getGuild().getMemberById(client.getSelfUser().getId());

            if (bot.getVoiceState().getChannel() == null) {
                Resmessage.error(event, "**I'm not connected to a voice channel :x:**");
                return;
            }

            Resmessage.send(event, "**Disconnected from voice channel :white_check_mark:**");
        } else {
            try {
                queue.getAudioHandler().destroy();

                event.getGuild().getAudioManager().closeAudioConnection();

                Resmessage.send(event, "**Disconnected from voice channel :white_check_mark:**");
            } catch (Exception e) {
                System.out.println("An error occurred while trying to disconnect from the voice channel.");
            }

            Queues.removeQueue(event.getGuild().getId());
        }
    }
}