package com.Commands.music;

import com.AudioClasses.BaseSongData;
import com.functions.Resmessage;
import com.utils.Command;
import com.utils.YoutubeUtils;
import java.util.Arrays;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class SearchCmd implements Command {
    private final int MAX_RESULTS = 10;

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            Resmessage.error(event, "You need to provide a search query.");

            return;
        }

        String query = String.join(" ", args);

        List<BaseSongData> searchResults = YoutubeUtils.searchSongs(query);

        if (searchResults.isEmpty()) {
            Resmessage.error(event, "No results found for `" + query + "`.");

            return;
        }

        EmbedBuilder embed = new EmbedBuilder();
        StringBuilder builder = new StringBuilder();

        embed.setTitle("Choose");
        embed.setColor(0x008000);

        for (int i = 0; i < MAX_RESULTS; i++) {
            builder.append("**[").append(i + 1).append("]** `").append(searchResults.get(i).getTitle())
                    .append("`\n");
        }

        embed.setDescription("Choose a number between 1 - " + MAX_RESULTS + "\n\n" + builder.toString());

        MessageChannel channel = event.getChannel();

        channel.sendMessageEmbeds(embed.build()).queue(message -> {
            event.getJDA().addEventListener(new Collector(searchResults, event));
        });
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
        return "search";
    }

    @Override
    public String getDescription() {
        return "Search for a song";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("sea");
    }

    private class Collector extends ListenerAdapter {

        private List<BaseSongData> searchResults;
        private Timer timer;

        public Collector(List<BaseSongData> searchResults, MessageReceivedEvent event) {
            this.searchResults = searchResults;

            timer = new Timer();
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    Resmessage.error(event, "Search timed out.");

                    event.getJDA().removeEventListener(Collector.this);
                }
            }, 30000);
        }

        @SuppressWarnings("null")
        @Override
        public void onMessageReceived(MessageReceivedEvent event) {
            if (event.getAuthor().isBot()) {
                return;
            }

            if (!event.getChannel().equals(event.getChannel())) {
                return;
            }

            String message = event.getMessage().getContentRaw();

            if (!message.matches("\\d+")) {
                return;
            }

            int index = Integer.parseInt(message) - 1;

            if (index < 0 || index >= MAX_RESULTS) {
                return;
            }

            BaseSongData videoInfo = searchResults.get(index);

            Play play = new Play();

            play.execute(event.getJDA(), event,
                    new String[] { videoInfo.getUrl() });

            timer.cancel();

            event.getJDA().removeEventListener(this);
        }
    }
}