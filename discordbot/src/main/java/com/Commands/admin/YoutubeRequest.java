package com.Commands.admin;

import com.utils.Command;
import com.utils.YoutubeUtils;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class YoutubeRequest implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        boolean youtubeRequestFinished = YoutubeUtils.youtubeRequestFinished;

        EmbedBuilder embed = new EmbedBuilder();

        if (youtubeRequestFinished) {
            embed.setTitle("Youtube Request");
            embed.setDescription("Youtube requests finished.");
            embed.setColor(0xFF0000);
        } else {
            // false

            embed.setTitle("Youtube Request");
            embed.setDescription("Youtube requests enabled");
            embed.setColor(0x006400);
        }

        embed.setTimestamp(event.getMessage().getTimeCreated());

        event.getChannel().sendMessageEmbeds(embed.build()).queue();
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
        return "youtuberequest";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Show the status of the youtube request";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("ytrequest", "ytreq", "ytq");
    }
}