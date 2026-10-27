package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Seek implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue.isPaused()) {
            event.getChannel().sendMessage("Please resume the player before seeking!").queue();
            return;
        }

        if (args.length < 1) {
            event.getChannel().sendMessage("Please provide a time to seek to!").queue();
            return;
        }

        int seek;

        try {
            seek = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("Please provide a valid number!").queue();
            return;
        }

        if (seek < 0) {
            event.getChannel().sendMessage("Please provide a positive number!").queue();
            return;
        }

        Song currentSong = queue.getCurrentSong();

        if (currentSong.getDuration() < seek) {
            event.getChannel().sendMessage("The song is not that long!").queue();
            return;
        }

        if (queue.getPlayback() == null) {
            event.getChannel().sendMessage("Nothing is playing right now!").queue();
            return;
        }

        queue.getPlayback().seek(seek);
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
        return "seek";
    }

    @Override
    public String getDescription() {
        return "Seeks to a specific time in the song";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}