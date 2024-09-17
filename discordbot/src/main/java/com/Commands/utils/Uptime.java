package com.Commands.utils;

import com.Events.Ready;
import com.utils.Command;
import java.time.Instant;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Uptime implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent message, String[] args) {
        long uptime = (Ready.readyTime / 1000);

        String uptimeTimestamp = "<t:" + uptime + ":R>";

        EmbedBuilder uptimeEmbed = new EmbedBuilder()
                .setTitle("Client Uptime")
                .setDescription("**Uptime**: " + uptimeTimestamp)
                .setColor(0x006400)
                .setTimestamp(Instant.now());

        message.getChannel().sendMessageEmbeds(uptimeEmbed.build()).queue();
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
        return "uptime";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }

    @Override
    public String getDescription() {
        return "Shows the bot's uptime.";
    }

}
