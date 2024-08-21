package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Resume implements Command {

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
        return "resume";
    }

    @Override
    public String getDescription() {
        return "Resume the player";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("res");
    }
}