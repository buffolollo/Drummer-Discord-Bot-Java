package com.Commands;

import com.functions.Resmessage;
import com.github.kiulian.downloader.model.videos.VideoInfo;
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

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            Resmessage.error(event, "You need to provide a search query.");

            return;
        }

        String query = String.join(" ", args);

        List<VideoInfo> searchResults = YoutubeUtils.searchSongs(query);

        if (searchResults.isEmpty()) {
            Resmessage.error(event, "No results found for `" + query + "`.");

            return;
        }

        EmbedBuilder embed = new EmbedBuilder();

        embed.setTitle("🔎 Search results for: " + query);
        embed.setColor(0x1F8B4C);

        for (int i = 0; i < 10; i++) {
            VideoInfo videoInfo = searchResults.get(i);
            embed.addField((i + 1) + ". " + videoInfo.details().title(),
                    "[Link](https://www.youtube.com/watch?v=" + videoInfo.details().videoId() + ")",
                    false);
        }

        embed.setFooter("Type <number> to play a song.");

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
    public List<String> getAliases() {
        return Arrays.asList("sea");
    }

    private class Collector extends ListenerAdapter {

        private List<VideoInfo> searchResults;
        private Timer timer;

        public Collector(List<VideoInfo> searchResults, MessageReceivedEvent event) {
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

            if (index < 0 || index >= 10) {
                return;
            }

            VideoInfo videoInfo = searchResults.get(index);

            Play play = new Play();

            play.execute(event.getJDA(), event,
                    new String[] { "https://www.youtube.com/watch?v=" + videoInfo.details().videoId() });

            timer.cancel();

            event.getJDA().removeEventListener(this);
        }
    }
}