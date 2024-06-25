package com.Commands;

import java.awt.Color;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.utils.CommandExecutor;
import com.utils.Utils;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class NowPlaying extends CommandExecutor {
    public NowPlaying() {
        super.voice = true;
        super.queue = true;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        Song currentSong = queue.getCurrentSong();
        String title = currentSong.getTitle();
        Member member = currentSong.getMember();
        String avatarUrl = member.getUser().getAvatarUrl();
        String thumbnail = currentSong.getThumbnail();
        int durationInSeconds = currentSong.getDuration();
        int playbackDuration = queue.getAudioHandler().getPlayingTime();

        String durationFormatted = Utils.formatDuration(durationInSeconds);
        String playbackFormatted = Utils.formatDuration(playbackDuration);

        int progressBarLength = 20;
        int progress = (int) ((double) playbackDuration / durationInSeconds * progressBarLength);
        StringBuilder progressBar = new StringBuilder();
        for (int i = 0; i < progressBarLength; i++) {
            if (i < progress) {
                progressBar.append("●");
            } else {
                progressBar.append("○");
            }
        }

        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle("Now Playing 🎶");
        embed.setDescription(String.format("[%s](%s)", title, currentSong.getUrl()));
        embed.addField("Duration", durationFormatted, true);
        embed.addField("Progress", playbackFormatted + " / " + durationFormatted, true);
        embed.addField("Time Bar", progressBar.toString(), false);
        embed.setFooter("Requested by " + member.getUser().getName(), avatarUrl);
        embed.setThumbnail(thumbnail);
        embed.setColor(Color.GREEN);

        event.getChannel().sendMessageEmbeds(embed.build()).queue();
    }
}