package com.Commands;

import java.awt.Color;

import com.utils.CommandExecutor;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class createEmbed extends CommandExecutor {
    public createEmbed() {
        super.queue = false;
        super.voice = false;
    }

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
}
