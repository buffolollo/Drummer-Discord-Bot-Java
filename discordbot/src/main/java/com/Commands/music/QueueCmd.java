package com.Commands.music;

import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.functions.Resmessage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.AudioClasses.Queue;
import com.utils.Command;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class QueueCmd implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue.getSongs().isEmpty()) {
            Resmessage.error(event, "The queue is currently empty.");

            return;
        }

        if (queue.getSongs().size() < 2) {
            Resmessage.error(event, "There is no queue after this song");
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

        StringBuilder songsBuilder = new StringBuilder();
        EmbedBuilder embed = new EmbedBuilder();

        embed.setColor(0x006400);
        embed.setAuthor("Queue", "https://img.icons8.com/color/2x/rhombus-loader.gif");
        embed.setThumbnail(currentlyPlaying.getThumbnail());

        int start = (currentPage - 1) * 10;

        for (int i = start; i < start + 10; i++) {
            if (i >= totalSongs) {
                break;
            }

            Song song = songsInQueue.get(i);

            songsBuilder.append(i + 1).append(".").append(" [").append(song.getTitle()).append("](")
                    .append(song.getUrl()).append(")\n");
        }

        embed.setDescription(
                "Now Playing:\n[" + currentlyPlaying.getTitle() + "](" + currentlyPlaying.getUrl() + ")\n\nQueue:\n"
                        + songsBuilder.toString());

        event.getChannel()
                .sendMessage("Songs: " + (queue.getSongs().size() - 1) + "\nPage: " + currentPage + " of " + pageCount)
                .addEmbeds(embed.build())
                .queue();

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