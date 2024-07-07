package com.functions;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.AudioClasses.SongData;
import com.utils.SongType;
import com.utils.Utils;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class QueueHandler {
    public static void handle(JDA client, MessageReceivedEvent message, SongData songData) {
        queueHandler(client, message, songData, false);
    }

    public static void handle(JDA client, MessageReceivedEvent message, SongData songData, boolean playlist) {
        queueHandler(client, message, songData, playlist);
    }

    private static void queueHandler(JDA client, MessageReceivedEvent message, SongData songData, boolean playlist) {
        String guildId = message.getGuild().getId();

        Queue queue = Queues.getQueue(guildId);

        Song song = new Song(songData, message);

        if (queue == null) {
            Queue queuenew = new Queue(guildId, message);

            Queues.addQueue(guildId, queuenew);

            queuenew.addSong(song);

            PlayStream.playStream(client, queuenew, message);
        } else {
            if (!Utils.checkQueue(message)) {
                return;
            }

            queue.addSong(song);

            if (!playlist) {
                sendEmbedSong(song, message, queue.getSongs().size() - 1);
            }
        }
    }

    private static void sendEmbedSong(Song song, MessageReceivedEvent message, int positionInQueue) {
        EmbedBuilder embed = new EmbedBuilder()
                .setFooter("Positioned " + positionInQueue + " in the queue")
                .setColor(0x006400)
                .setAuthor("The song was added to the queue", "https://img.icons8.com/color/2x/cd--v3.gif")
                .setThumbnail(song.getThumbnail())
                .addField("Name", song.getTitle(), false);

        if (song.getType() == SongType.Types.ATTACHMENT) {
            embed.addField("Attachment", "Yes", false);
        } else {
            embed.addField("Visual", String.valueOf(song.getViews()), false);
            embed.addField("Length", Utils.formatDuration(song.getDuration()), false);
        }

        embed.addField("Requested by", song.getRequested().getUser().getName(), false);

        message.getChannel().sendMessageEmbeds(embed.build()).queue();
    }
}
