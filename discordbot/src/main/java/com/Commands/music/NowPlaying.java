package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.utils.Command;
import com.utils.SongType;
import com.utils.Utils;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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

        // getPlayingTime() is already absolute: the handler adds the seek offset
        // (baseOffsetMs) to the audio frames actually played. Adding
        // queue.getAddTime() on top counted that offset a second time, which is
        // what produced impossible positions such as "06:42 / 04:27" after
        // seeking.
        int playbackDuration = Math.max(0, queue.getAudioHandler().getPlayingTime());

        // Frame granularity can overshoot by a frame or two (and by the whole
        // track at EOF); never show a position past the end.
        if (durationInSeconds > 0) {
            playbackDuration = Math.min(playbackDuration, durationInSeconds);
        }

        String durationFormatted = Utils.formatDuration(durationInSeconds);
        String playbackFormatted = Utils.formatDuration(playbackDuration);

        int progressBarLength = 20;
        int progress = durationInSeconds > 0
                ? (int) ((double) playbackDuration / durationInSeconds * progressBarLength)
                : 0;
        progress = Math.max(0, Math.min(progressBarLength, progress));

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
            embed.addField("Artist", Objects.requireNonNull(currentSong.getChannelName()), false);
            embed.addField("Views", Objects.requireNonNull(String.valueOf(currentSong.getViews())), false);
        }

        embed.addField("Time", playbackFormatted + " / " + durationFormatted, false);
        embed.addField("Progress", Objects.requireNonNull(progressBar.toString()), false);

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