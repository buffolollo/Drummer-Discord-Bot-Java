package com.Commands.admin;

import com.utils.Command;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class ServerStats implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        List<Guild> guilds = client.getGuilds();

        // Create a modifiable list from the unmodifiable list
        guilds = new ArrayList<>(guilds);

        // Sort guilds by member count in descending order
        guilds.sort((g1, g2) -> Integer.compare(g2.getMemberCount(), g1.getMemberCount()));

        // Create a StringBuilder to build the message
        StringBuilder messageBuilder = new StringBuilder();
        messageBuilder.append("**Server Stats:**\n");

        // Append each guild's name and member count to the message
        guilds.forEach(guild -> {
            messageBuilder.append(String.format("**%s**: %d members\n", guild.getName(), guild.getMemberCount()));
        });

        // Create an embed message
        MessageEmbed embed = new EmbedBuilder()
                .setTitle("Server Stats")
                .setDescription(messageBuilder.toString())
                .setColor(0x006400)
                .build();

        // Send the embed message
        event.getChannel().sendMessageEmbeds(embed).queue();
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
        return "serverstats";
    }

    @Override
    public String getDescription() {
        return "This is a command";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("ss", "sstats");
    }

    @Override
    public boolean isID() {
        return true;
    }
}