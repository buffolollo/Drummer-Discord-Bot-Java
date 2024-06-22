package com.functions;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.AudioClasses.SongData;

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
            queue.addSong(song);

            if (playlist) {
                return;
            }

            message.getChannel().sendMessage("Song: `" + song.getTitle() + "` **added to queue**").queue();
        }
    }
}
