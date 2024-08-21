package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Remove implements Command {
    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue.getSongs().size() < 2) {
            event.getChannel().sendMessage("There is only one song in the queue!").queue();
            return;
        }

        int index;

        try {
            index = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("Please enter a valid number!").queue();
            return;
        }

        Song song = queue.removeSong(index);

        if (song != null) {
            event.getChannel().sendMessage("**Song removed: `" + song.getTitle() + "`!**").queue();
        } else {
            event.getChannel().sendMessage("Please enter a number in the correct range!").queue();
        }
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
        return "remove";
    }

    @Override
    public String getDescription() {
        return "Remove a song from the queue";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("rm");
    }
}
