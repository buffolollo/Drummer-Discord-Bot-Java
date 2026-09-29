package com.Commands.utils;

import com.functions.Resmessage;
import com.utils.Command;
import com.utils.YAMLConfig;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class CheckFFmpeg implements Command {
    private static final Logger LOGGER = LogManager.getLogger(CheckFFmpeg.class);

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        try {
            ProcessBuilder pb = new ProcessBuilder(YAMLConfig.config.get("ffmpegPath").toString(), "-version");
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {

                String firstLine = bufferedReader.readLine();
                if (firstLine != null) {
                    LOGGER.info("FFmpeg check: " + firstLine);
                }

                while (bufferedReader.readLine() != null) {
                }
            }

            int exitCode = process.waitFor();
            process.destroy();

            if (exitCode == 0) {
                Resmessage.send(event, "✅ FFmpeg is installed and working!");
            } else {
                Resmessage.error(event, "⚠️ FFmpeg returned error code " + exitCode + "!");
                LOGGER.error("FFmpeg check failed with exit code: " + exitCode);
            }

        } catch (Exception e) {
            Resmessage.error(event, "⚠️ FFmpeg is not installed or not working! Please check the logs.");
            LOGGER.error("FFmpeg execution failed! Exception: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean needQueue() {
        return false;
    }

    @Override
    public boolean needVoice() {
        return false;
    }

    @Override
    public String getName() {
        return "checkffmpeg";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Check if FFmpeg is installed";
    }

    @Override
    public List<String> getAliases() {
        return Arrays.asList("chf", "chffmpeg", "ff");
    }
}