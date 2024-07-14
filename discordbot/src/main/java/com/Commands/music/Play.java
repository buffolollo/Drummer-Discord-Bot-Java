package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.functions.Resmessage;
import com.functions.Search;

import com.github.kiulian.downloader.YoutubeDownloader;
import com.utils.Command;
import com.utils.Utils;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Play implements Command {

    YoutubeDownloader downloader = new YoutubeDownloader();

    @SuppressWarnings("null")
    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            Queue queue = Queues.getQueue(event.getGuild().getId());

            if (queue != null) {
                if (queue.isPaused()) {
                    Resume resume = new Resume();

                    resume.execute(client, event, args);
                } else {
                    Pause pause = new Pause();

                    pause.execute(client, event, args);
                }

                return;
            }

            Resmessage.error(event, "You need to provide a YouTube video URL.");

            return;
        }

        Member bot = event.getGuild().getMemberById(client.getSelfUser().getId());

        if (bot.getVoiceState().getChannel() == null) {
            Utils.createVoiceConnection(event);

            Resmessage.send(event, "**👍 Joined** `" + event.getMember().getVoiceState().getChannel().getName() + "`");
        }

        String query = String.join(" ", args);

        Search.search(query, client, event);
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
        return "p";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("ppp", "pppp", "ppppp", "pppppp", "ppppppp", "pppppppp", "ppppppppp", "pppppppppp",
                "ppppppppppp");
    }
}
