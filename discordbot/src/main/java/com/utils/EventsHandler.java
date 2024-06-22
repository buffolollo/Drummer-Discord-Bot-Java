package com.utils;

import com.Events.CommandListener;

import net.dv8tion.jda.api.JDA;

public class EventsHandler {
    private JDA client;

    public EventsHandler(JDA client) {
        this.client = client;
        registerEvents();
    }

    private void registerEvents() {
        client.addEventListener(new CommandListener(client));
    }
}
