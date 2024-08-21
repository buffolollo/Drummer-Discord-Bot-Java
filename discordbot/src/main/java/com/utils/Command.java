package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import java.util.List;

public interface Command {
    void execute(JDA client, MessageReceivedEvent message, String[] args);

    boolean needQueue();

    boolean needVoice();

    String getName();

    List<String> getAliases();

    String getDescription();

    default boolean isID() {
        return false;
    }

    default boolean isAdmin() {
        return false;
    }
}