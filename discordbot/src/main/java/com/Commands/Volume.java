package com.Commands;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Volume extends CommandExecutor {
    public Volume() {
        super.voice = true;
        super.queue = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (args.length < 1) {
            event.getChannel().sendMessage("**You need to specify a volume level :x:**").queue();
            return;
        }

        int volume = 100;

        try {
            volume = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("**Volume must be a number :x:**").queue();

            return;
        }

        if (event.getMember().getId() != "690637465341526077") {
            if (volume < 0 || volume > 100) {
                event.getChannel().sendMessage("**Volume must be between 0 and 100 :x:**").queue();

                return;
            }
        }

        queue.setVolume(volume);

        event.getChannel().sendMessage("**Volume set to " + volume + ":white_check_mark:**").queue();
    }
}