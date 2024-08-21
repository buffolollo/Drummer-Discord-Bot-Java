package com.Commands.music;

import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.AudioClasses.Queue;
import com.utils.Command;
import core.GLA;
import genius.SongSearch;
import genius.SongSearch.Hit;
import java.io.IOException;
import java.util.LinkedList;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Lyrics implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        Song song = queue.getCurrentSong();

        GLA saercher = new GLA();

        try {
            SongSearch s = saercher.search(song.getTitle());

            if (s == null) {
                event.getChannel().sendMessage("No lyrics found for " + song.getTitle()).queue();
                return;
            }

            LinkedList<Hit> hits = s.getHits();

            if (hits == null || hits.isEmpty()) {
                event.getChannel().sendMessage("No lyrics found for " + song.getTitle()).queue();
                return;
            }

            String lyrics = hits.get(0).fetchLyrics();

            // generate multiple embed messages

            int i = 0;
            while (i < lyrics.length()) {
                EmbedBuilder eb = new EmbedBuilder();

                eb.setTitle("Lyrics for " + song.getTitle());
                eb.setDescription(lyrics.substring(i, Math.min(i + 4096, lyrics.length())));
                eb.setTimestamp(event.getMessage().getTimeCreated());
                eb.setColor(0x006400);

                event.getChannel().sendMessageEmbeds(eb.build()).queue();

                i += 4096;

            }
        } catch (IOException e) {
            e.printStackTrace();

            event.getChannel().sendMessage("There was an error trying to search lyrics.").queue();
        }
    }

    @Override
    public boolean needQueue() {
        return false;
    }

    @Override
    public boolean needVoice() {
        return false;
    }

    @Override
    public String getName() {
        return "lyrics";
    }

    @Override
    public String getDescription() {
        return "Get the lyrics for the current song";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }

}
