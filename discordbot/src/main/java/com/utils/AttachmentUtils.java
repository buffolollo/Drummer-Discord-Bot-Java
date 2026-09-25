package com.utils;

import com.AudioClasses.SongData;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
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

    @SuppressWarnings("resource")
    public static CompletableFuture<SongData> createSongData(String filePath) {
        String[] command = {
                YAMLConfig.config.get("ffprobePath").toString(),
                "-v", "error",
                "-show_entries", "format=duration",
                "-of", "default=noprint_wrappers=1:nokey=1",
                filePath
        };

        return CompletableFuture.supplyAsync(() -> {
            try {
                Process process = new ProcessBuilder(command).start();
                // process.waitFor();

                Scanner s = new Scanner(process.getInputStream()).useDelimiter("\\A");

                String duration = s.hasNext() ? s.next() : "";

                s.close();

                double d = Double.parseDouble(duration);
                int durationInSeconds = (int) Math.round(d);

                String fileUrl = filePath.split("\\?")[0];
                String title = null;
                if (isJellyfinUrl(filePath)) {
                    String[] command1 = {
                            YAMLConfig.config.get("ffprobePath").toString(),
                            "-v", "error",
                            "-show_entries", "format_tags=title",
                            "-of", "default=noprint_wrappers=1:nokey=1",
                            filePath
                    };

                    try {
                        Process process1 = new ProcessBuilder(command1).start();
                        Scanner scanner = new Scanner(process1.getInputStream()).useDelimiter("\\A");
                        title = scanner.hasNext() ? scanner.next().trim() : "Unknown Title";
                        scanner.close();
                    } catch (IOException e) {
                        logger.error("Error processing Jellyfin URL: " + filePath, e);
                    }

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
            } catch (IOException e) {
                e.printStackTrace();

                return null;
            }
        });

    }

}
