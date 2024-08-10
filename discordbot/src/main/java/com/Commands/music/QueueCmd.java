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
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.message.react.MessageReactionAddEvent;
import net.dv8tion.jda.api.events.message.react.MessageReactionRemoveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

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

        // @SuppressWarnings("unchecked")
        // ArrayList<Song> songsInQueue = (ArrayList<Song>) queue.getSongs().clone();

        ArrayList<EmbedBuilder> embeds = embedGenerator(queue);

        if (queue.getSongs().size() < 12) {
            event.getChannel().sendMessage("Songs: " + (queue.getSongs().size() - 1))
                    .addEmbeds(embeds.get(0).build()).queue();
            return;
        }

        Message message = event.getChannel()
                .sendMessage("Songs: " + (queue.getSongs().size() - 1) + "\nQueue page: " + 1)
                .addEmbeds(embeds.get(0).build())
                .complete();

        Emoji emoji = Emoji.fromUnicode("⬅️");
        Emoji emoji2 = Emoji.fromUnicode("➡️");

        message.addReaction(emoji).complete();
        message.addReaction(emoji2).complete();

        event.getJDA().addEventListener(new Collector(event.getMessage(), message, embeds, queue));
    }

    private ArrayList<EmbedBuilder> embedGenerator(Queue queue) {
        ArrayList<EmbedBuilder> embeds = new ArrayList<>();

        Song currentSong = queue.getCurrentSong();
        String thumbnail = currentSong.getThumbnail();

        int songs = queue.getSongs().size() < 11 ? queue.getSongs().size() : 11;

        System.out.println("Songs: " + songs);

        for (int i = 1; i < queue.getSongs().size(); i += 10) {
            if (songs > queue.getSongs().size()) {
                songs = queue.getSongs().size();
            }

            ArrayList<Song> songsInQueue = new ArrayList<>(queue.getSongs().subList(i, songs));

            songs += 10;
            int j = i;

            EmbedBuilder embed = new EmbedBuilder();

            embed.setColor(0x006400);
            embed.setAuthor("Queue", "https://img.icons8.com/color/2x/rhombus-loader.gif");
            embed.setThumbnail(thumbnail);

            StringBuilder songsBuilder = new StringBuilder();

            for (Song song : songsInQueue) {
                songsBuilder.append(j).append(".").append(" [").append(song.getTitle()).append("](")
                        .append(song.getUrl()).append(")\n");

                j++;
            }

            embed.setDescription(
                    "Now playing:\n[" + currentSong.getTitle() + "](" + currentSong.getUrl() + ")\n\nQueue:\n"
                            + songsBuilder.toString());

            embeds.add(embed);
        }

        return embeds;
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

    private class Collector extends ListenerAdapter {
        Message messageBot, messageAuthor;
        ArrayList<EmbedBuilder> embeds;
        Queue queue;
        int currentPage = 0;

        public Collector(Message messageAuthor, Message messageBot, ArrayList<EmbedBuilder> embeds, Queue queue) {
            this.messageAuthor = messageAuthor;
            this.messageBot = messageBot;
            this.embeds = embeds;
            this.queue = queue;
        }

        @SuppressWarnings("null")
        @Override
        public void onMessageReactionAdd(MessageReactionAddEvent event) {

            if (!event.getMessageId().equals(messageBot.getId()) || event.getUser().isBot()) {
                return;
            }

            if (!messageAuthor.getAuthor().getId().equals(event.getUser().getId())) {
                return;
            }

            switch (event.getReaction().getEmoji().getName()) {
                case "⬅️": {
                    if (currentPage == 0) {
                        return;
                    }

                    currentPage--;

                    messageBot
                            .editMessage("Songs: " + (queue.getSongs().size() - 1) + "\nQueue page: "
                                    + (currentPage + 1) + "/"
                                    + embeds.size())
                            .setEmbeds(embeds.get(currentPage).build()).complete();

                    break;
                }

                case "➡️": {
                    if (currentPage == embeds.size() - 1) {
                        return;
                    }

                    currentPage++;

                    messageBot
                            .editMessage("Songs: " + (queue.getSongs().size() - 1) + "\nQueue page: "
                                    + (currentPage + 1) + "/"
                                    + embeds.size())
                            .setEmbeds(embeds.get(currentPage).build()).complete();

                    break;
                }

                default:
                    break;
            }

            event.getReaction().removeReaction(event.getUser()).queue();
        }
    }
}