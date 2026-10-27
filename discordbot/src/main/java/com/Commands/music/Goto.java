package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Goto implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            event.getChannel().sendMessage("Please provide a number to go to.").queue();
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("Please provide a valid number.").queue();

            return;
        }

        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue == null || queue.getPlayback() == null) {
            event.getChannel().sendMessage("No queue").queue();

            return;
        }

        // index 0 is the playing song, so valid jumps are 1..size-1
        if (index < 1 || index >= queue.size()) {
            event.getChannel().sendMessage("Invalid number.").queue();

            return;
        }

        queue.getPlayback().gotoIndex(index);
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
        return "goto";
    }

    @Override
    public String getDescription() {
        return "Go to a specific song in the queue";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}