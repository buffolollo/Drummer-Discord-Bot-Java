package com.utils;

import com.AudioClasses.SongData;
import com.audio.ProcessRunner;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

public class SoundCloudUtils {
    private static final Logger logger = LogManager.getLogger(SoundCloudUtils.class);

    public static SongData getSongDataByUrl(String url) {
        List<String> command = List.of(
                "./yt-dlp_linux",
                "--no-playlist",
                "-f", "bestaudio",
                "--dump-json",
                "-q",
                "--no-warnings",
                url);

        logger.info("Executing yt-dlp dump-json for SoundCloud: " + url);

        try {
            String jsonOutput = ProcessRunner.output(command, ProcessRunner.DEFAULT_TIMEOUT_MS);

            if (jsonOutput == null || jsonOutput.isEmpty()) {
                logger.error("No output from yt-dlp for SoundCloud: " + url);
                return null;
            }

            JsonObject jsonObject = JsonParser.parseString(jsonOutput).getAsJsonObject();

            String title = jsonObject.has("title") && !jsonObject.get("title").isJsonNull()
                    ? jsonObject.get("title").getAsString()
                    : "Unknown Title";
            String thumbnail = jsonObject.has("thumbnail") && !jsonObject.get("thumbnail").isJsonNull()
                    ? jsonObject.get("thumbnail").getAsString()
                    : "";
            String channelName = jsonObject.has("uploader") && !jsonObject.get("uploader").isJsonNull()
                    ? jsonObject.get("uploader").getAsString()
                    : "Unknown Channel";
            int duration = jsonObject.has("duration") && !jsonObject.get("duration").isJsonNull()
                    ? (int) jsonObject.get("duration").getAsDouble()
                    : 0;
            String id = jsonObject.has("id") && !jsonObject.get("id").isJsonNull()
                    ? jsonObject.get("id").getAsString()
                    : "Unknown";

            String streamUrl = jsonObject.has("url") && !jsonObject.get("url").isJsonNull()
                    ? jsonObject.get("url").getAsString()
                    : null;

            if (streamUrl != null) {
                return new SongData(title, thumbnail, id, url, channelName, streamUrl, duration,
                        0, SongType.Types.SOUNDCLOUD, url);
            } else {
                logger.error("Failed to extract stream URL for SoundCloud: " + url);
                return null;
            }
        } catch (Exception e) {
            logger.error("Fatal error fetching SoundCloud SongData via yt-dlp for " + url, e);
            return null;
        }
    }
}
