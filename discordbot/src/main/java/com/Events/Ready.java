package com.Events;

import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.events.GenericEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.EventListener;

public class Ready implements EventListener {

    @Override
    public void onEvent(GenericEvent event) {
        if (event instanceof ReadyEvent) {
            System.out.println("API is ready!");
            System.out.println("Guilds in: " + event.getJDA().getGuilds().size());
            System.out.println(event.getJDA().getSelfUser().getName() + " Ready now!");

            Activity activity = Activity.playing("Mangiare la mamma");
            event.getJDA().getPresence().setActivity(activity);
        }
        // throw new UnsupportedOperationException("Unimplemented method 'onEvent'");
    }
}
