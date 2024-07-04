package com.Commands;

import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.AudioClasses.Queue;
import com.utils.Command;
import com.utils.Utils;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class QueueCmd implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue.getSongs().isEmpty()) {
            event.getChannel().sendMessage("The queue is currently empty.").queue();

            return;
        }

        @SuppressWarnings("unchecked")
        ArrayList<Song> songsInQueue = (ArrayList<Song>) queue.getSongs().clone();

        songsInQueue.remove(0);

        int totalSongs = songsInQueue.size();
        int pageCount = (int) Math.ceil((double) totalSongs / 10);
        int currentPage = 1;

        // Handle page navigation
        if (args.length > 0) {
            try {
                currentPage = Integer.parseInt(args[0]);

                if (currentPage < 1 || currentPage > pageCount) {
                    event.getChannel().sendMessage("Invalid page number.").queue();

                    return;
                }
            } catch (NumberFormatException e) {
                event.getChannel().sendMessage("Invalid page number.").queue();

                return;
            }
        }

        Song currentlyPlaying = queue.getCurrentSong();

        EmbedBuilder embed = new EmbedBuilder();

        embed.setColor(Color.GREEN);
        embed.setTitle("Music Queue for " + event.getGuild().getName());
        embed.setDescription(
                "**Currently Playing:**\n" + currentlyPlaying.getTitle() + " ("
                        + Utils.formatDuration(currentlyPlaying.getDuration()) + ")");
        embed.setThumbnail(currentlyPlaying.getThumbnail());
        embed.addField("Queue size", songsInQueue.size() + " songs", false);
        embed.addField("Page " + currentPage + " of " + pageCount, "\u200B", false);

        int start = (currentPage - 1) * 10;

        for (int i = start; i < start + 10; i++) {
            if (i >= totalSongs) {
                break;
            }

            Song song = songsInQueue.get(i);

            embed.addField("[" + (i + 1) + "] " + song.getTitle(),
                    "Duration: " + Utils.formatDuration(song.getDuration()), false);
        }

        event.getChannel().sendMessageEmbeds(embed.build()).queue();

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
        return "queue";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("q");
    }
}