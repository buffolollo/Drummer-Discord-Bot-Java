package com.utils;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.reflections.Reflections;
import java.util.Set;

public class EventHandler {
    public static void registerEvents(JDA jda, String packageName) {
        Reflections reflections = new Reflections(packageName);
        Set<Class<? extends ListenerAdapter>> eventClasses = reflections.getSubTypesOf(ListenerAdapter.class);

        for (Class<? extends ListenerAdapter> eventClass : eventClasses) {
            try {
                ListenerAdapter eventHandler = eventClass.getDeclaredConstructor().newInstance();
                jda.addEventListener(eventHandler);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}
