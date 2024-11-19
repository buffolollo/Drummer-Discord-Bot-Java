package com.Events;

import com.utils.Color;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Ready extends ListenerAdapter {
    private static Logger logger = LogManager.getLogger(Ready.class);
    public static long readyTime;

    @SuppressWarnings("null")
    @Override
    public void onReady(ReadyEvent event) {
        readyTime = System.currentTimeMillis();

        logger.info("Guilds in: " + event.getJDA().getGuilds().size());

        logger.info(Color.print("BLUE", "Ayo, back in track baby"));
        logger.info(Color.print("GREEN", "Logged in as " + event.getJDA().getSelfUser().getName(), true));

        Activity activity = Activity.listening("high quality music!");
        event.getJDA().getPresence().setActivity(activity);

        // throw new UnsupportedOperationException("Unimplemented method 'onEvent'");
    }
}
