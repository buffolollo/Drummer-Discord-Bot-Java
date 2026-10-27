package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.AudioClasses.SongData;
import com.audio.AudioExecutors;
import com.audio.PlaybackSession;
import com.functions.PlayStream;
import com.functions.Resmessage;
import com.utils.Command;
import com.utils.Redis;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Enqueues every track currently held by the Redis cache.
 *
 * <p>
 * Duplicates are filtered twice: the cache itself is de-duplicated by
 * {@link Redis#getCachedSongs()} (via {@link SongData#dedupeKey()}), and tracks
 * that are already in the guild queue are skipped here, so running the command
 * repeatedly does not append the same collection over and over.
 *
 * <p>
 * The Redis read and the metadata copy run on the IO pool; only the reply hops
 * back to the channel. If nothing was playing, playback is started through
 * {@link PlayStream#playStream} exactly like {@code !play} does.
 */
public class CacheQueue implements Command {
    private static final Logger LOGGER = LogManager.getLogger(CacheQueue.class);

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        String guildId = event.getGuild().getId();

        // Same atomic get-or-create as !play: the command must work even when
        // nothing has been queued in this guild yet.
        Queue queue = Queues.getOrCreate(guildId, id -> new Queue(id, event));
        queue.setAcceptingRequests(true);

        // Nothing is playing yet, so the batch must kick playback off; if a
        // track is already running it will simply pick these up when it ends.
        boolean idle = !queue.hasAudioHandler();

        AudioExecutors.<Void>supplyIo(() -> {
            try {
                PlaybackSession session = queue.getCurrentSession();

                if (session != null && session.isCancelled()) {
                    return null;
                }

                List<SongData> cachedSongs = Redis.getCachedSongs();

                if (cachedSongs.isEmpty()) {
                    removeEmptyQueue(guildId, queue);
                    Resmessage.error(event, "The cache is empty! Play something to fill it.");
                    return null;
                }

                // Seed with what is already queued so a second run (or a song
                // that is currently playing) is not added again.
                Set<String> seen = new HashSet<>();

                for (Song song : queue.getSongs()) {
                    seen.add(song.dedupeKey());
                }

                List<Song> batch = new ArrayList<>();
                int duplicates = 0;

                for (SongData songData : cachedSongs) {
                    if (session != null && session.isCancelled()) {
                        return null;
                    }

                    if (songData == null || !seen.add(songData.dedupeKey())) {
                        duplicates++;
                        continue;
                    }

                    batch.add(new Song(songData, event));
                }

                if (batch.isEmpty()) {
                    removeEmptyQueue(guildId, queue);
                    Resmessage.error(event, "All " + cachedSongs.size()
                            + " cached tracks are already in the queue!");
                    return null;
                }

                queue.addSongs(batch);

                if (idle) {
                    PlayStream.playStream(client, queue, event);
                }

                String message = "✅ Added **" + batch.size() + "** cached track"
                        + (batch.size() == 1 ? "" : "s") + " to the queue";

                if (duplicates > 0) {
                    message += " • skipped **" + duplicates + "** duplicate"
                            + (duplicates == 1 ? "" : "s");
                }

                Resmessage.send(event, message + "!");
            } catch (Exception e) {
                LOGGER.error("Failed to enqueue the Redis cache in guild {}", guildId, e);
                Resmessage.error(event, "⚠️ Could not load the cache into the queue.");
            }

            return null;
        });
    }

    /**
     * Drops the queue this command created when it ended up adding nothing, so
     * an empty cache cannot leave a phantom queue behind.
     */
    private static void removeEmptyQueue(String guildId, Queue queue) {
        if (queue.isEmpty() && !queue.hasAudioHandler()) {
            Queues.removeQueue(guildId, queue);
        }
    }

    @Override
    public boolean needQueue() {
        // The queue may not exist yet: this command creates it.
        return false;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "cachequeue";
    }

    @Override
    public String getDescription() {
        return "Adds every song from the Redis cache to the queue, skipping duplicates";
    }

    @Override
    public List<String> getAliases() {
        return List.of("cqa", "playcache");
    }
}
