package com.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ConfigurationBuilder;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class CommandHandler {
    private static final Logger logger = LogManager.getLogger(CommandHandler.class);

    private static String packageName;
    private static final Map<String, Command> commands = new HashMap<>();

    public static void registerCommands(String pName) {
        packageName = pName;

        Reflections reflections = new Reflections(new ConfigurationBuilder()
                .forPackage(packageName)
                .addScanners(Scanners.SubTypes,
                        Scanners.TypesAnnotated,
                        Scanners.MethodsAnnotated,
                        Scanners.FieldsAnnotated,
                        Scanners.Resources,
                        Scanners.MethodsParameter,
                        Scanners.MethodsSignature,
                        Scanners.MethodsReturn,
                        Scanners.ConstructorsParameter,
                        Scanners.ConstructorsSignature));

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

        logger.info("Registered " + i + " commands.");
    }

    private static void clearCommand() {
        commands.clear();
        logger.info("Commands cleared.");
    }

    public static void reloadCommands() {
        clearCommand();
        registerCommands(packageName);
        logger.info("Commands reloaded.");
    }

    public static Command getCommand(String name) {
        return commands.get(name.toLowerCase());
    }

    public static Map<String, Command> getCommands() {
        return commands;
    }

    public static Map<String, Command> getCommandsUnique() {
        Map<String, Command> mainCommands = new HashMap<>();
        for (Command command : commands.values()) {
            mainCommands.put(command.getName().toLowerCase(), command);
        }
        return mainCommands;
    }
    
}
