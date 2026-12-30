package com.functions;

import java.util.Objects;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Resmessage {
    public static void send(MessageReceivedEvent channel, String content) {
        channel.getChannel().sendMessage(Objects.requireNonNull(content)).queue();
    }

    public static void send(MessageReceivedEvent channel, EmbedBuilder embed) {
        channel.getChannel().sendMessageEmbeds(embed.build()).queue();
    }

    public static void error(MessageReceivedEvent channel, String content) {
        channel.getChannel().sendMessage(Objects.requireNonNull(content)).queue();
    }

    public static void error(MessageReceivedEvent channel, EmbedBuilder embed) {
        channel.getChannel().sendMessageEmbeds(embed.build()).queue();
    }
}
