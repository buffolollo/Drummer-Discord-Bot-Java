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
            seek = parseTime(args[0]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("Please provide a valid time, e.g. `90`, `1:30` or `1:02:15`!")
                    .queue();
            return;
        }

        if (queue.getPlayback() == null) {
            event.getChannel().sendMessage("Nothing is playing right now!").queue();
            return;
        }

        Song currentSong = queue.getCurrentSong();

        if (currentSong == null) {
            event.getChannel().sendMessage("Nothing is playing right now!").queue();
            return;
        }

        // Seeking to (or past) the end makes the track finish instantly; the
        // handler clamps too, but rejecting here gives a useful message.
        if (currentSong.getDuration() > 0 && seek >= currentSong.getDuration()) {
            event.getChannel().sendMessage("The song is not that long!").queue();
            return;
        }

        queue.getPlayback().seek(seek);
    }

    /**
     * Parses {@code ss}, {@code mm:ss} or {@code hh:mm:ss} into seconds.
     *
     * @param value the user supplied time
     * @return the time in seconds
     * @throws NumberFormatException if the value is not a valid time
     */
    private static int parseTime(String value) {
        String[] parts = value.split(":");

        if (parts.length > 3) {
            throw new NumberFormatException("too many components");
        }

        int seconds = 0;

        for (String part : parts) {
            int component = Integer.parseInt(part);

            if (component < 0) {
                throw new NumberFormatException("negative component");
            }

            seconds = seconds * 60 + component;
        }

        return seconds;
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