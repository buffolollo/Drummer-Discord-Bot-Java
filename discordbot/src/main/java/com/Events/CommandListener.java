package com.Events;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.AudioClasses.Queues;
import com.Commands.Disconnect;
import com.Commands.NowPlaying;
import com.Commands.Pause;
import com.Commands.Ping;
import com.Commands.Play;
import com.Commands.Skip;
import com.Commands.Volume;
import com.Commands.QueueCmd;
import com.Commands.Resume;
import com.Commands.Shuffle;
import com.Commands.createEmbed;
import com.utils.CommandExecutor;

public class CommandListener extends ListenerAdapter {
    private final Map<String, CommandExecutor> commands = new HashMap<>();
    private JDA client;
    private ExecutorService executorService;

    public CommandListener(JDA client) {
        this.client = client;
        this.executorService = Executors.newFixedThreadPool(20);

        registerCommand("ping", new Ping());
        registerCommand("embed", new createEmbed());
        registerCommand("skip", new Skip());
        registerCommand(new String[] { "queue", "q" }, new QueueCmd());
        registerCommand("ppp", new Play());
        registerCommand(new String[] { "volume", "vol" }, new Volume());
        registerCommand(new String[] { "disconnect", "dis" }, new Disconnect());
        registerCommand("pause", new Pause());
        registerCommand("resume", new Resume());
        registerCommand(new String[] { "nowplaying", "np" }, new NowPlaying());
        registerCommand(new String[] { "shuffle", "sh" }, new Shuffle());
    }

    private void registerCommand(String commandName, CommandExecutor commandExecutor) {
        commands.put(commandName, commandExecutor);
    }

    private void registerCommand(String[] aliases, CommandExecutor commandExecutor) {
        for (String alias : aliases) {
            commands.put(alias, commandExecutor);
        }
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        try {
            if (event.getAuthor().isBot()) {
                return;
            }

            if (!event.isFromGuild()) {
                return;
            }

            String message = event.getMessage().getContentRaw();

            if (message.startsWith("!")) {
                String[] commandArgs = message.substring(1).split(" ");
                String commandName = commandArgs[0].toLowerCase();

                if (commands.containsKey(commandName)) {
                    CommandExecutor commandExecutor = commands.get(commandName);

                    if (commandExecutor.voice) {
                        if (event.getMember().getVoiceState().getChannel() == null) {
                            event.getChannel().sendMessage("**You must be in a voice channel to use this command :x:**")
                                    .queue();

                            return;
                        }
                    }

                    if (commandExecutor.queue) {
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

                    Runnable task = new CommandTask(client, event, args, commandExecutor);
                    executorService.execute(task);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();

            event.getChannel().sendMessage("An error occurred while executing the command Thread.").queue();
        }
    }

    private class CommandTask implements Runnable {
        private JDA client;
        private MessageReceivedEvent event;
        private String[] args;
        private CommandExecutor commandExecutor;

        public CommandTask(JDA client, MessageReceivedEvent event, String[] args, CommandExecutor commandExecutor) {
            this.client = client;
            this.event = event;
            this.args = args;
            this.commandExecutor = commandExecutor;
        }

        @Override
        public void run() {
            commandExecutor.execute(client, event, args);
        }
    }
}