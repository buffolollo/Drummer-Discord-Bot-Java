package com.Commands.utils;

import com.functions.Resmessage;
import com.utils.Command;
import com.utils.CommandHandler;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Reload implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Resmessage.send(event, "Doing...");

        CommandHandler.reloadCommands();

        return;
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
        return "reload";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "reload commands";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("rl");
    }
}