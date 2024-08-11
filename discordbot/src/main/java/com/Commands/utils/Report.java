package com.Commands.utils;

import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Report implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            event.getChannel().sendMessage("You must specify an error").queue();

            return;
        }

        String error = String.join("%20", args);

        String command = "curl -X POST https://api.telegram.org/bot" + "7069733372:AAFgvdShFOLU4eZ8wWq7ejk4S3Ui5T1GzLQ"
                +
                "/sendMessage -d chat_id=" + "-1002227340787" + "&text=" + "Errore" + "%20" + error + "%20"
                + event.getAuthor().getName();

        try {
            Runtime.getRuntime().exec(command);
        } catch (Exception e) {
            e.printStackTrace();
        }

        event.getChannel().sendMessage("Error reported!").queue();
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
    public List<String> getAliases() {
        return Arrays.asList("error", "bug");
    }
}