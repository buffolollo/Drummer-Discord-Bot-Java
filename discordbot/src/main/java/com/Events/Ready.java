package com.Events;

import com.utils.Color;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class Ready extends ListenerAdapter {
    public static long readyTime;

    @SuppressWarnings("null")
    @Override
    public void onReady(ReadyEvent event) {
        readyTime = System.currentTimeMillis();

        System.out.println("Guilds in: " + event.getJDA().getGuilds().size());

        System.out.println(Color.print("BLUE", "Ayo, back in track baby"));
        System.out.println(Color.print("GREEN", "Logged in as " + event.getJDA().getSelfUser().getName(), true));

        Activity activity = Activity.listening("high quality music!");
        event.getJDA().getPresence().setActivity(activity);

        // throw new UnsupportedOperationException("Unimplemented method 'onEvent'");
    }
}
