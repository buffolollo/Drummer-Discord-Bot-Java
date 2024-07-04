package com.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.reflections.Reflections;

public class CommandHandler {
    private static final Map<String, Command> commands = new HashMap<>();

    public static void registerCommands(String packageName) {
        Reflections reflections = new Reflections(packageName);
        Set<Class<? extends Command>> commandClasses = reflections.getSubTypesOf(Command.class);
        int i = 0;

        for (Class<? extends Command> commandClass : commandClasses) {
            try {
                Command command = commandClass.getDeclaredConstructor().newInstance();
                commands.put(command.getName().toLowerCase(), command);

                if (command.getAliases() != null) {
                    for (String alias : command.getAliases()) {
                        commands.put(alias.toLowerCase(), command);
                    }
                }

                i++;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        System.out.println("Registered " + i + " commands.");
    }

    public static Command getCommand(String name) {
        return commands.get(name.toLowerCase());
    }
}
