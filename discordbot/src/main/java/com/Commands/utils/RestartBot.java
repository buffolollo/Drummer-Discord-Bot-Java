package com.Commands.utils;

import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class RestartBot implements Command {
    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        try {
            ProcessBuilder pb = new ProcessBuilder("docker", "restart", "drummerbotjava");

            pb.redirectErrorStream(true);

            Process process = pb.start();

            process.waitFor();

            event.getChannel().sendMessage("Restarting the bot...").queue();
        } catch (Exception e) {
            e.printStackTrace();
            event.getChannel().sendMessage("Failed to restart the bot.").queue();
        }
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
        return "restartbot";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Extremely dangerous command. Private use only.";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("rbot");
    }
}
