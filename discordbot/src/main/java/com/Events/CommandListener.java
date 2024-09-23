package com.Events;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.AudioClasses.Queues;
import com.utils.Command;
import com.utils.CommandHandler;
import com.utils.YAMLConfig;

public class CommandListener extends ListenerAdapter {
    private final static ExecutorService executorService = Executors.newFixedThreadPool(20);

    @SuppressWarnings("null")
    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        JDA client = event.getJDA();

        try {
            if (event.getAuthor().isBot()) {
                return;
            }

            if (!event.isFromGuild()) {
                return;
            }

            String message = event.getMessage().getContentRaw();

            if (message.startsWith(YAMLConfig.config.get("prefix").toString())) {
                if (event.getAuthor().getId().equals("573114737303224360")) {
                    event.getChannel().sendMessage(
                            "**Sorry edo (stupid asshole faggot); Since the bot was created due to Joele's incompetence in bot development, Drummer is not working for this server, stop wasting time with that worthless piece of shit!**")
                            .queue();

                    return;
                }

                String[] commandArgs = message.substring(1).split(" ");
                String commandName = commandArgs[0].toLowerCase();

                Command command = CommandHandler.getCommand(commandName);

                if (command == null) {
                    return;
                }

                if (command.isID() && !event.getAuthor().getId().equals(YAMLConfig.config.get("id"))) {
                    return;
                }

                if (command.isAdmin() && !event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
                    event.getChannel()
                            .sendMessage("**You must have the `Administrator` permission to use this command :x:**")
                            .queue();
                    return;
                }

                if (command.needVoice()) {
                    if (event.getMember().getVoiceState().getChannel() == null) {
                        event.getChannel().sendMessage("**You must be in a voice channel to use this command :x:**")
                                .queue();

                        return;
                    }

                    Member bot = event.getGuild().getMemberById(client.getSelfUser().getId());

                    if (bot.getVoiceState().getChannel() != null) {
                        if (!bot.getVoiceState().getChannel().equals(event.getMember().getVoiceState().getChannel())) {
                            event.getChannel()
                                    .sendMessage(
                                            "**The bot is playing in another voice channel!**")
                                    .queue();

                            return;
                        }
                    }

                }

                if (command.needQueue()) {
                    if (Queues.getQueue(event.getGuild().getId()) == null) {
                        event.getChannel().sendMessage("**There is no queue :x:**")
                                .queue();

                        return;
                    }

                    if (Queues.getQueue(event.getGuild().getId()).getSongs().isEmpty()) {
                        event.getChannel().sendMessage("**There is no queue :x:**")
                                .queue();

                        return;
                    }
                }

                String[] args = new String[commandArgs.length - 1];
                System.arraycopy(commandArgs, 1, args, 0, args.length);

                Runnable task = new CommandTask(event.getJDA(), event, args, command);
                executorService.execute(task);
            }

        } catch (Exception e) {
            e.printStackTrace();

            event.getChannel().sendMessage("There was an error trying to execute that command!").queue();
        }

    }

    private class CommandTask implements Runnable {
        private JDA client;
        private MessageReceivedEvent event;
        private String[] args;
        private Command command;

        public CommandTask(JDA client, MessageReceivedEvent event, String[] args, Command command) {
            this.client = client;
            this.event = event;
            this.args = args;
            this.command = command;
        }

        @Override
        public void run() {
            command.execute(client, event, args);
        }
    }
}