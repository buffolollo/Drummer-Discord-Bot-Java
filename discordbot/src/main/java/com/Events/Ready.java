package com.Events;

import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class Ready extends ListenerAdapter {

    @SuppressWarnings("null")
    @Override
    public void onReady(ReadyEvent event) {
        System.out.println("Guilds in: " + event.getJDA().getGuilds().size());
        System.out.println(event.getJDA().getSelfUser().getName() + " Ready now!");

        Activity activity = Activity.listening("high quality music!");
        event.getJDA().getPresence().setActivity(activity);

        // throw new UnsupportedOperationException("Unimplemented method 'onEvent'");
    }
}
