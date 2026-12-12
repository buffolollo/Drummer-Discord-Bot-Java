package com.Commands.utils;

import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class BaseCommand implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        event.getChannel().sendMessage("Comando base eseguito!").queue();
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
        return "basecommand";
    }

    // Internal template command: keep it out of the public help listing,
    // like createEmbed and Test.
    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "This is the base command";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}