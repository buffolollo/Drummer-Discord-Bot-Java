package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.utils.Command;
import com.utils.SongType;
import com.utils.Utils;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class NowPlaying implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        Song currentSong = queue.getCurrentSong();
        Member member = currentSong.getRequested();

        int durationInSeconds = currentSong.getDuration();
        int playbackDuration = (queue.getAudioHandler().getPlayingTime() + queue.getAddTime());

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

        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor("Now playing", "https://img.icons8.com/color/2x/rhombus-loader.gif")
                .setThumbnail(currentSong.getThumbnail())
                .setColor(0x006400)
                .addField("Name", "[" + currentSong.getTitle() + "](" + currentSong.getUrl() + ")", false)
                .addField("Requested by", member.getUser().getName(), false);

        if (currentSong.getType() != SongType.Types.ATTACHMENT) {
            embed.addField("Artist", currentSong.getChannelName(), false);
            embed.addField("Views", String.valueOf(currentSong.getViews()), false);
        }

        embed.addField("Time", playbackFormatted + " / " + durationFormatted, false);
        embed.addField("Progress", progressBar.toString(), false);

        event.getChannel().sendMessageEmbeds(embed.build()).queue();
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
        return "nowplaying";
    }

    @Override
    public String getDescription() {
        return "Shows the currently playing song";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("np");
    }
}