package com.Commands;

import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class BaseCommand extends CommandExecutor {
    public BaseCommand() {
        super.queue = false;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        event.getChannel().sendMessage("Comando base eseguito!").queue();
    }
}