package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.functions.Resmessage;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Disconnect implements Command {

    @SuppressWarnings("null")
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

                event.getGuild().getAudioManager().setSendingHandler(null);

                Resmessage.send(event, "**Disconnected from voice channel :white_check_mark:**");
            } catch (Exception e) {
                System.out.println("An error occurred while trying to disconnect from the voice channel.");
            }

            Queues.removeQueue(event.getGuild().getId());
        }
    }

    @Override
    public boolean needQueue() {
        return false;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "disconnect";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("dis");
    }
}