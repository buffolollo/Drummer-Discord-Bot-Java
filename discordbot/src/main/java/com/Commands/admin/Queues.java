package com.Commands.admin;

import com.AudioClasses.Queue;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Queues implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Map<String, Queue> queues = com.AudioClasses.Queues.getQueues();

        StringBuilder stringBuilder = new StringBuilder();

        for (Map.Entry<String, Queue> entry : queues.entrySet()) {
            Queue queue = entry.getValue();

            stringBuilder.append(queue.getAudioChannel().getName() + " - " + queue.getGuildId());

            stringBuilder.append("\n");
        }

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Queues Servers")
                .setDescription("Server music usage: " + queues.size() + "\n" + stringBuilder.toString())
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
        return "queues";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Show the queues servers";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("qs");
    }
}