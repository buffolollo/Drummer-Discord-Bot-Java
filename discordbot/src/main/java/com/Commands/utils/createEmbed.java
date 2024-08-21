package com.Commands.utils;

import java.awt.Color;
import java.util.List;
import com.utils.Command;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class createEmbed implements Command {
    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        EmbedBuilder embed = new EmbedBuilder();

        embed.setTitle("Titolo dell'embed");
        embed.setDescription("Descrizione dell'embed");
        embed.addField("Campo 1", "Valore 1", false);
        embed.addField("Campo 2", "Valore 2", false);
        embed.addField("Campo 3", "Valore 3", false);
        embed.setColor(Color.GREEN);
        embed.setTimestamp(null);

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
        return "embed";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "useless";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}
