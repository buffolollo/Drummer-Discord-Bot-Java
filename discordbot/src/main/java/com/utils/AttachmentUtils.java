package com.utils;

import com.AudioClasses.SongData;
import com.audio.AudioExecutors;
import com.audio.ProcessRunner;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class AttachmentUtils {
    private static final Logger logger = LogManager.getLogger(AttachmentUtils.class);

    private static final List<String> SUPPORTED_EXTENSIONS = Arrays.asList(".mp3", ".flac", ".m4a", ".wav");

    public static boolean isSongAttachment(String link) {
        if (link == null || !link.contains(".")) {
            return false;
        }
        String fileExtension = link.substring(link.lastIndexOf("."));
        return SUPPORTED_EXTENSIONS.contains(fileExtension);
    }

    public static boolean isDiscordUrl(String query) {
        String discordAttachmentRegex = "^https://(cdn\\.discordapp\\.com|media\\.discordapp\\.net)/attachments/\\d+/\\d+/.+";
        Pattern pattern = Pattern.compile(discordAttachmentRegex);
        return pattern.matcher(query).matches();
    }

    public static boolean isJellyfinUrl(String query) {
        String jellyfinUrlRegex = "https://jellyfin\\.[^/]+/Items/[a-f0-9]+/Download\\?api_key=[a-f0-9]+";
        Pattern pattern = Pattern.compile(jellyfinUrlRegex);
        return pattern.matcher(query).matches();
    }

    /**
     * Probes an attachment/Jellyfin URL and builds its song metadata.
     *
     * <p>
     * Runs on {@link com.audio.AudioExecutors}'s IO pool and every ffprobe call
     * is bounded by {@link ProcessRunner}, so a hung probe cannot leak a child
     * process or pin a thread.
     *
     * @param filePath the direct media URL
     * @return future completed with the metadata, or null when probing fails
     */
    public static CompletableFuture<SongData> createSongData(String filePath) {
        return AudioExecutors.supplyIo(() -> {
            try {
                List<String> command = List.of(
                        YAMLConfig.config.get("ffprobePath").toString(),
                        "-v", "error",
                        "-show_entries", "format=duration",
                        "-of", "default=noprint_wrappers=1:nokey=1",
                        filePath);

                String duration = ProcessRunner.output(command, ProcessRunner.DEFAULT_TIMEOUT_MS);

                double d = Double.parseDouble(duration == null ? "" : duration.trim());
                int durationInSeconds = (int) Math.round(d);

                String fileUrl = filePath.split("\\?")[0];
                String title = null;

                if (isJellyfinUrl(filePath)) {
                    List<String> titleCommand = List.of(
                            YAMLConfig.config.get("ffprobePath").toString(),
                            "-v", "error",
                            "-show_entries", "format_tags=title",
                            "-of", "default=noprint_wrappers=1:nokey=1",
                            filePath);

                    String probed = ProcessRunner.firstLine(titleCommand, ProcessRunner.DEFAULT_TIMEOUT_MS);

                    title = probed == null || probed.isBlank() ? "Unknown Title" : probed;
                } else {
                    title = new File(fileUrl).getName();
                }

                String thumbnail = "https://i5.walmartimages.com/asr/bb1f5892-cc21-4324-a03b-c00e7f17b1d0.3321af55b6129f7e5bb2ce2a0b7f9667.jpeg";
                String id = "Attachment";
                String channelName = "Media Omitted";

                SongData songData = new SongData(
                        title,
                        thumbnail,
                        id,
                        filePath,
                        channelName,
                        filePath,
                        durationInSeconds,
                        0,
                        SongType.Types.ATTACHMENT,
                        filePath);

                return songData;
            } catch (NumberFormatException e) {
                logger.error("ffprobe returned no usable duration for " + filePath, e);

                return null;
            } catch (Exception e) {
                logger.error("Error building song data for " + filePath, e);

                return null;
            }
        });
    }

}
