package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Skip implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue == null || queue.getPlayback() == null) {
            event.getChannel().sendMessage("No queue").queue();

            return;
        }

        queue.getPlayback().skip(false);

        event.getChannel().sendMessage("Song skipped").queue();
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
        return "skip";
    }

    @Override
    public String getDescription() {
        return "Skip the current song";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("sk");

    }
}