package com.Commands;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Shuffle extends CommandExecutor {
    public Shuffle() {
        super.voice = true;
        super.queue = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue.getSongs().isEmpty()) {
            event.getChannel().sendMessage("The queue is currently empty.").queue();
            return;
        }

        queue.shuffle();

        event.getChannel().sendMessage("Queue has been shuffled.").queue();
    }
}