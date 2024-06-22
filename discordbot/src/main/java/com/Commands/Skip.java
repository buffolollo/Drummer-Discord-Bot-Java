package com.Commands;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Skip extends CommandExecutor {
    public Skip() {
        super.voice = true;
        super.queue = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue == null) {
            event.getChannel().sendMessage("No queue").queue();
        } else {
            queue.getAudioHandler().skipSong();

            event.getChannel().sendMessage("Song skipped").queue();
        }
    }
}