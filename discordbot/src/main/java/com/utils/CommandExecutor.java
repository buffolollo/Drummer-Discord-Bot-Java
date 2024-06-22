package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public abstract class CommandExecutor {
    public boolean queue = false;
    public boolean voice = false;

    public abstract void execute(JDA client, MessageReceivedEvent event, String[] args);
}