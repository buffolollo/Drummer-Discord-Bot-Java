package com.Commands.admin;

import com.utils.Command;
import java.lang.management.ManagementFactory;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Stats implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        EmbedBuilder embed = new EmbedBuilder();

        com.sun.management.OperatingSystemMXBean os = (com.sun.management.OperatingSystemMXBean) ManagementFactory
                .getOperatingSystemMXBean();

        long physicalMemorySize = os.getTotalMemorySize();
        long freePhysicalMemory = os.getFreeMemorySize();
        long freeSwapSize = os.getFreeSwapSpaceSize();
        long commitedVirtualMemorySize = os.getCommittedVirtualMemorySize();

        embed.setTitle("Bot Stats");
        embed.addField("Physical Memory Size", String.valueOf((physicalMemorySize / (1024 * 1024))), true);
        embed.addField("Free Physical Memory", String.valueOf((freePhysicalMemory / (1024 * 1024))), true);
        embed.addField("Free Swap Size", String.valueOf((freeSwapSize / (1024 * 1024))), true);
        embed.addField("Commited Virtual Memory Size", String.valueOf((commitedVirtualMemorySize / (1024 * 1024))),
                true);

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
        return "stats";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Show bot stats";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}