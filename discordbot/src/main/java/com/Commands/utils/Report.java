package com.Commands.utils;

import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Report implements Command {
    private static final Logger LOGGER = LogManager.getLogger(Report.class);

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            event.getChannel().sendMessage("⚠️ **Error Reporting**\n\nPlease specify the error you'd like to report.")
                    .queue();

            return;
        }

        String error = String.join(" ", args);
        String author = event.getAuthor().getName();
        String authorId = event.getAuthor().getId();
        String channelName = event.getChannel().getName();
        String serverName = event.getGuild().getName();

        String command = "curl -X POST https://api.telegram.org/bot" + "7069733372:AAFgvdShFOLU4eZ8wWq7ejk4S3Ui5T1GzLQ"
                + "/sendMessage -d chat_id=" + "-1002227340787"
                + "&text=";

        String message = "🚨 **New Error Report** 🚨"
                + "%0A%0A**Reported Error:**%20" + error
                + "%0A**Reported by:**%20" + author + "%20(ID: " + authorId + ")"
                + "%0A**Channel:**%20" + channelName
                + "%0A**Server:**%20" + serverName
                + "%0A%0A**Timestamp:**%20" + java.time.LocalDateTime.now().toString();

        message = message.replace(" ", "%20");

        command += message;

        try {
            new ProcessBuilder("sh", "-c", command).start();

            LOGGER.info("Error report sent to Telegram.");
        } catch (Exception e) {
            LOGGER.error("Failed to send error report to Telegram: " + e.getMessage());
        }

        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle("🚨 New Error Report");
        embed.setDescription("An error has been reported by a user. Details are as follows:");
        embed.addField("Reported Error", Objects.requireNonNull(error), false);
        embed.addField("Reported by", author + " (ID: " + authorId + ")", false);
        embed.addField("Channel", channelName, false);
        embed.addField("Server", serverName, false);
        embed.addField("Timestamp", Objects.requireNonNull(java.time.LocalDateTime.now().toString()), false);
        embed.setColor(0xed2121); // Setting the embed color to red for error
        embed.setFooter("Error reporting system", event.getJDA().getSelfUser().getEffectiveAvatarUrl());

        TextChannel channel = client.getTextChannelById("1273257315717349468");

        try {
            if (channel == null) {
                throw new Exception("Channel not found");
            }

            channel.sendMessage("<@690637465341526077>").addEmbeds(embed.build()).queue();
        } catch (Exception e) {
            LOGGER.error("Failed to send error report to Discord channel: " + e.getMessage());
        }

        event.getChannel().sendMessage(
                "✅ **Error Reported!**\n\nThank you, " + author + "! Your report has been submitted successfully.")
                .queue();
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
        return "report";
    }

    @Override
    public String getDescription() {
        return "Report a bug / error / issue to the developer.";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("error", "bug");
    }
}