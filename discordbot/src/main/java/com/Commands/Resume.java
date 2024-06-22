package com.Commands;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Resume extends CommandExecutor {
    public Resume() {
        super.voice = true;
        super.queue = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (!queue.isPaused()) {
            event.getChannel().sendMessage("Player is not paused!").queue();
        } else {
            queue.setPaused(false);

            event.getChannel().sendMessage("Player resumed!").queue();
        }
    }
}