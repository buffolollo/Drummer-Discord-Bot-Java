package com.Commands.music;

import com.AudioClasses.SongData;
import com.functions.Resmessage;
import com.utils.Command;
import com.utils.Redis;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class showRedisCache implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        List<SongData> cachedSongs = Redis.getCachedSongs();

        if (cachedSongs.isEmpty()) {
            Resmessage.error(event, "The cache is empty! Play something to fill it.");
            return;
        }

        StringBuilder description = new StringBuilder("**Songs currently ready in cache:**\n\n");

        int limit = Math.min(cachedSongs.size(), 10);
        for (int i = 0; i < limit; i++) {
            SongData song = cachedSongs.get(i);
            description.append("**").append(i + 1).append(".** `")
                    .append(song.getTitle()).append("`\n");
        }

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("🗂️ Audio Cache")
                .setColor(0x006400)
                .setDescription(description.toString())
                .setFooter("Type `!cache <number>` to play them instantly!");

        Resmessage.send(event, embed);

        if (args.length > 0) {
            try {
                int songIndex = Integer.parseInt(args[0]) - 1;
                if (songIndex >= 0 && songIndex < cachedSongs.size()) {
                    SongData selectedSong = cachedSongs.get(songIndex);

                    Play playCommand = new Play();
                    playCommand.execute(client, event, new String[] { selectedSong.getUrl() });
                } else {
                    Resmessage.error(event, "Invalid index! Enter a number between 1 and " + cachedSongs.size());
                }
            } catch (NumberFormatException e) {
                Resmessage.error(event, "Please enter a valid number!");
            }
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
        return "cache";
    }

    @Override
    public String getDescription() {
        return "redis cache songs";
    }

    @Override
    public List<String> getAliases() {
        return List.of("redis", "rc");
    }
}