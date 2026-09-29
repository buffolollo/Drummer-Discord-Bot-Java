package com.Commands.admin;

import com.utils.Command;
import java.time.Instant;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Version implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        String version = com.utils.Version.markdownVersion();

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(0x006400) // Dark green, consistent with the rest of the bot
                .setAuthor(client.getSelfUser().getName() + " • Release Notes", null,
                        client.getSelfUser().getEffectiveAvatarUrl())
                .setTitle("📦 Version `" + com.utils.Version.VERSION + "`")
                .setDescription("**Release Notes:**\n" + version)

                .setFooter("Version " + com.utils.Version.VERSION + " • Updated",
                        client.getSelfUser().getEffectiveAvatarUrl())
                .setTimestamp(Instant.now());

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
        return "version";
    }

    @Override
    public String getDescription() {
        return "This is the version command";
    }

    @Override
    public List<String> getAliases() {
        return List.of("v", "ver");
    }

    @Override
    public boolean isID() {
        return true;
    }
}