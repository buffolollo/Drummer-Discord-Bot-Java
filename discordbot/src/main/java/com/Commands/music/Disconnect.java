package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.functions.Resmessage;
import com.utils.Command;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Disconnect implements Command {
    private static final Logger LOGGER = LogManager.getLogger(Disconnect.class);

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (event.getGuild().getAudioManager().getConnectedChannel() == null) {
            Resmessage.error(event, "**I'm not connected to a voice channel :x:**");
            return;
        }

        if (queue != null) {
            // cancels the session and destroys the handler, which kills FFmpeg
            queue.shutdown();

            Queues.removeQueue(event.getGuild().getId(), queue);
        }

        try {
            event.getGuild().getAudioManager().closeAudioConnection();

            event.getGuild().getAudioManager().setSendingHandler(null);

            Resmessage.send(event, "🛑 Disconnected and loading interrupted.");
        } catch (Exception e) {
            LOGGER.error("An error occurred while trying to disconnect from the voice channel.", e);

            Resmessage.error(event, "**An error occurred while trying to disconnect from the voice channel :x:**");
        }
    }

    @Override
    public boolean needQueue() {
        return false;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "disconnect";
    }

    @Override
    public String getDescription() {
        return "Disconnect the bot from the voice channel";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("dis");
    }
}