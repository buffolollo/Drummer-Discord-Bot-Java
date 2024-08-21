package com.Commands.utils;

import com.utils.Command;
import com.utils.CommandHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Help implements Command {

    private static final int FIELDS_PER_EMBED = 25;

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Map<String, Command> commands = CommandHandler.getCommands();
        List<EmbedBuilder> embeds = createEmbeds(commands);

        for (EmbedBuilder embed : embeds) {
            event.getChannel().sendMessageEmbeds(embed.build()).queue();
        }
    }

    private List<EmbedBuilder> createEmbeds(Map<String, Command> commands) {
        List<EmbedBuilder> embeds = new ArrayList<>();
        EmbedBuilder embed = createBaseEmbed();
        int fieldCount = 0;

        for (String key : commands.keySet()) {
            if (fieldCount >= FIELDS_PER_EMBED) {
                embeds.add(embed);
                embed = createBaseEmbed();
                fieldCount = 0;
            }

            Command c = commands.get(key);

            if (c.isID()) {
                continue;
            }

            String aliases = getFormattedAliases(c.getAliases());
            String description = c.getDescription() + (aliases.isEmpty() ? "" : "\n**Aliases:** " + aliases);
            embed.addField(c.getName(), description, false);
            fieldCount++;
        }

        if (fieldCount > 0) {
            embeds.add(embed);
        }

        return embeds;
    }

    private EmbedBuilder createBaseEmbed() {
        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle("Available Commands");
        embed.setColor(0x00FFFF);
        embed.setDescription("Here are all the commands you can use:");
        return embed;
    }

    private String getFormattedAliases(List<String> aliases) {
        if (aliases == null || aliases.isEmpty()) {
            return "";
        }
        return String.join(", ", aliases);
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
        return "help";
    }

    @Override
    public String getDescription() {
        return "Displays a list of all available commands.";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}
