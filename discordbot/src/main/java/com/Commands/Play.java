package com.Commands;

import com.functions.Resmessage;
import com.functions.Search;

import com.github.kiulian.downloader.YoutubeDownloader;

import com.utils.CommandExecutor;
import com.utils.Utils;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Play extends CommandExecutor {
    public Play() {
        super.voice = true;
    }

    YoutubeDownloader downloader = new YoutubeDownloader();

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            event.getChannel().sendMessage("You need to provide a YouTube video URL.").queue();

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
}
