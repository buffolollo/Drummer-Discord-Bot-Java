package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.functions.Resmessage;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Swap implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        int song1, song2;

        try {
            song1 = Integer.parseInt(args[0]);
            song2 = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("Invalid song numbers").queue();

            return;
        }

        int status = queue.swapSong(song1, song2);

        if (status == -1) {
            Resmessage.error(event, "You need two different songs!");

            return;
        }

        if (status == -2) {
            Resmessage.error(event, "The minimum index is less than 1!");

            return;
        }

        if (status == -3) {
            Resmessage.error(event, "The maximum index is greater than the number of songs!");

            return;
        }

        Resmessage.send(event, "Swapped two songs!");
    }

    @Override
    public boolean needQueue() {
        return true;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "swap";
    }

    @Override
    public String getDescription() {
        return "Swap two songs in the queue";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("sw");
    }
}