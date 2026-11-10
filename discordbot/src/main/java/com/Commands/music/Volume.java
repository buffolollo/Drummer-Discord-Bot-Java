package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Volume implements Command {

    @SuppressWarnings("null")
    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (args.length < 1) {
            event.getChannel().sendMessage("The volume is **" + queue.getVolume() + "**").queue();
            return;
        }

        int volume = 100;

        try {
            volume = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("**Volume must be a number :x:**").queue();

            return;
        }

        if (!event.getMember().getId().equals("690637465341526077")) {
            if (volume < 0 || volume > 100) {
                event.getChannel().sendMessage("**Volume must be between 0 and 100 :x:**").queue();

                return;
            }
        }

        queue.setVolume(volume);

        // The volume is baked into the FFmpeg filter chain when the process is
        // spawned, so an already playing track must be restarted at the current
        // position for the new value to be audible.
        if (queue.getPlayback() != null) {
            queue.getPlayback().restartWithCurrentTime();
        }

        event.getChannel().sendMessage("**Volume set to " + queue.getVolume() + ":white_check_mark:**").queue();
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
        return "volume";
    }

    @Override
    public String getDescription() {
        return "Shows or sets the volume";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("vol");
    }
}