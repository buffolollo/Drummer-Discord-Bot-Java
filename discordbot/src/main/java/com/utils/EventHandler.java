package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ClasspathHelper;
import org.reflections.util.ConfigurationBuilder;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class EventHandler {
    private static final Logger logger = LogManager.getLogger(EventHandler.class);

    public static void registerEvents(JDA jda, String packageName) {
        Reflections reflections = new Reflections(new ConfigurationBuilder()
                .setUrls(ClasspathHelper.forPackage(packageName))
                .setScanners(Scanners.SubTypes)
                .filterInputsBy(input -> input != null && input.startsWith(packageName.replace('.', '/'))));

        Set<Class<? extends ListenerAdapter>> eventClasses = reflections.getSubTypesOf(ListenerAdapter.class);
        int i = 0;

        for (Class<? extends ListenerAdapter> eventClass : eventClasses) {
            try {
                ListenerAdapter eventHandler = eventClass.getDeclaredConstructor().newInstance();
                jda.addEventListener(eventHandler);
                i++;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        logger.info("Registered " + i + " events.");
    }
}
