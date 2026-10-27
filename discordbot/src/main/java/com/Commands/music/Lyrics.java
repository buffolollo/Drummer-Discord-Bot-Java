package com.Commands.music;

import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.functions.Resmessage;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.AudioClasses.Queue;
import com.utils.Command;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Lyrics implements Command {

    private static String cleanTitle(String rawTitle) {
        return rawTitle
                .replaceAll("(?i)\\((official|video|audio|lyric|lyrics|hd|4k|videoclip)\\)", "")
                .replaceAll("(?i)\\[(official|video|audio|lyric|lyrics|hd|4k|videoclip)\\]", "")
                .replaceAll("(?i)ft\\..*|feat\\..*", "")
                .trim();
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        Song song = queue.getCurrentSong();

        Resmessage.send(event, "Searching lyrics for `" + song.getTitle() + "`...");

        try {
            String title = cleanTitle(song.getTitle());
            String encodedQuery = URLEncoder.encode(title, StandardCharsets.UTF_8);

            String apiUrl = "https://lrclib.net/api/search?q=" + encodedQuery;

            HttpClient httpClient = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    // Lrclib requires a descriptive User-Agent to avoid blocking the request
                    .header("User-Agent", "DrummerBot/1.0.0 (https://github.com/buffolollo/Drummer-Discord-Bot-Java)")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 503) {
                Resmessage.error(event, "⚠️ The lyrics service is currently unavailable. Please try again later.");
                return;
            } else if (response.statusCode() != 200) {
                Resmessage.error(event,
                        "⚠️ Unable to retrieve the lyrics at the moment. Server error: " + response.statusCode());
                return;
            }

            JsonElement parsedElement = JsonParser.parseString(response.body());

            if (!parsedElement.isJsonArray()) {
                Resmessage.error(event, "Unexpected response format from the lyrics service.");
                return;
            }

            JsonArray jsonArray = parsedElement.getAsJsonArray();

            if (jsonArray.isEmpty()) {
                Resmessage.error(event, "No lyrics found for `" + song.getTitle() + "`");
                return;
            }

            String lyrics = null;
            for (JsonElement element : jsonArray) {
                JsonObject trackObj = element.getAsJsonObject();
                if (trackObj.has("plainLyrics") && !trackObj.get("plainLyrics").isJsonNull()) {
                    lyrics = trackObj.get("plainLyrics").getAsString();
                    break;
                }
            }

            if (lyrics == null || lyrics.trim().isEmpty()) {
                Resmessage.error(event, "Lyrics not available for this track (it may be instrumental).");
                return;
            }

            int i = 0;
            while (i < lyrics.length()) {
                EmbedBuilder eb = new EmbedBuilder();

                eb.setTitle(i == 0 ? "Lyrics: " + song.getTitle() : "Lyrics: " + song.getTitle() + " (Continued)");
                eb.setColor(0x006400);
                eb.setTimestamp(event.getMessage().getTimeCreated());

                int endIndex = Math.min(i + 4096, lyrics.length());

                if (endIndex < lyrics.length()) {
                    int lastNewline = lyrics.lastIndexOf('\n', endIndex);
                    if (lastNewline > i) {
                        endIndex = lastNewline;
                    }
                }

                eb.setDescription(lyrics.substring(i, endIndex));
                Resmessage.send(event, eb);

                i = endIndex;
                while (i < lyrics.length() && (lyrics.charAt(i) == '\n' || lyrics.charAt(i) == '\r')) {
                    i++;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();

            Resmessage.error(event, "There was an error trying to search for lyrics.");
        }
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
        return "lyrics";
    }

    @Override
    public String getDescription() {
        return "Get the lyrics for the current song";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }

}
