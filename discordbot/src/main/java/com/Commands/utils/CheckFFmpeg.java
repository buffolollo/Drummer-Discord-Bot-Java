package com.Commands.utils;

import com.utils.Command;
import com.utils.YAMLConfig;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class CheckFFmpeg implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        // check if ffmpeg is installed

        try {
            Process process = Runtime.getRuntime().exec(YAMLConfig.config.get("ffmpegPath").toString() + " -version");
            System.out.println("FFmpeg is installed!");

            // print log
            InputStream inputStream = process.getInputStream();
            InputStreamReader inputStreamReader = new InputStreamReader(inputStream);
            BufferedReader bufferedReader = new BufferedReader(inputStreamReader);
            String line;
            while ((line = bufferedReader.readLine()) != null) {
                System.out.println(line);
            }

            process.waitFor();
            process.destroy();

        } catch (Exception e) {
            System.out.println("FFmpeg is not installed!");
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
        return Arrays.asList("chf", "chffmpeg");
    }
}