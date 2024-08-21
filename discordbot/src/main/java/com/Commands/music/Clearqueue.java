package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Clearqueue implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        queue.clearQueue();

        event.getChannel().sendMessage("Queue cleared!").queue();
    }

    @Override
    public boolean needQueue() {
        return true;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "clearqueue";
    }

    @Override
    public String getDescription() {
        return "Clear the queue";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("cq");
    }
}