package com.Commands.admin;

import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Servers implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        List<Guild> guilds = client.getGuilds();

        StringBuilder stringBuilder = new StringBuilder();

        for (Guild guild : guilds) {
            stringBuilder.append("**" + guild.getName() + "**" + " - " + "`" + guild.getId() + "`");

            stringBuilder.append("\n");
        }

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Server of Drummer")
                .setDescription("Server: " + guilds.size() + "\n" + stringBuilder.toString())
                .setColor(0x006400) // Equivalent to DarkGreen in Discord's color palette
                .setTimestamp(event.getMessage().getTimeCreated());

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
        return "servers";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Show all servers where the bot is";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}