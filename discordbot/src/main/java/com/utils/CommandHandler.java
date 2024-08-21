package com.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.reflections.Reflections;
import org.reflections.scanners.Scanners;
import org.reflections.util.ConfigurationBuilder;

public class CommandHandler {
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

        System.out.println("Registered " + i + " commands.");
    }

    private static void clearCommand() {
        commands.clear();
        System.out.println("Commands cleared.");
    }

    public static void reloadCommands() {
        clearCommand();
        registerCommands(packageName);
        System.out.println("Commands reloaded.");
    }

    public static Command getCommand(String name) {
        return commands.get(name.toLowerCase());
    }

    public static Map<String, Command> getCommands() {
        return commands;
    }
}
