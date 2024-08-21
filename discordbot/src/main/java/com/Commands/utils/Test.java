package com.Commands.utils;

import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Test implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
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
        return "qwe";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Test command";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}