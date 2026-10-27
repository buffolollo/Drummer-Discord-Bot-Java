
package com.buffolollo;

import club.minnced.discord.jdave.interop.JDaveSessionFactory;
import com.Api.BotApi;
import com.AudioClasses.Queues;
import com.audio.AudioExecutors;
import com.utils.Color;
import com.utils.CommandHandler;
import com.utils.EventHandler;
import com.utils.PublicIPFinder;
import com.utils.Redis;
import com.utils.YAMLConfig;
import com.utils.YoutubeUtils;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.audio.AudioModuleConfig;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.Configurator;

public class Bot {
    private static final Logger logger = LogManager.getLogger(Bot.class);

    public static void main(String[] agrs) throws InterruptedException {
        Configurator.setAllLevels(LogManager.getRootLogger().getName(), Level.INFO);

        logger.info("Starting bot");

        try {
            YAMLConfig.load();
        } catch (Exception e) {
            logger.error(Color.print("RED", "Error loading config: " + e.getMessage()));

            return;
        }

        JDA jda = JDABuilder.createDefault(YAMLConfig.config.get("token").toString())
                .enableIntents(
                        GatewayIntent.GUILD_MEMBERS,
                        GatewayIntent.GUILD_MODERATION,
                        GatewayIntent.GUILD_EXPRESSIONS,
                        GatewayIntent.GUILD_WEBHOOKS,
                        // GatewayIntent.GUILD_INVITES,
                        GatewayIntent.GUILD_VOICE_STATES,
                        // GatewayIntent.GUILD_PRESENCES,
                        GatewayIntent.GUILD_MESSAGES,
                        GatewayIntent.GUILD_MESSAGE_REACTIONS,
                        GatewayIntent.GUILD_MESSAGE_TYPING,
                        GatewayIntent.DIRECT_MESSAGES,
                        GatewayIntent.DIRECT_MESSAGE_REACTIONS,
                        GatewayIntent.DIRECT_MESSAGE_TYPING,
                        GatewayIntent.MESSAGE_CONTENT,
                        GatewayIntent.SCHEDULED_EVENTS,
                        GatewayIntent.AUTO_MODERATION_CONFIGURATION,
                        GatewayIntent.AUTO_MODERATION_EXECUTION,
                        GatewayIntent.GUILD_MESSAGE_POLLS,
                        GatewayIntent.DIRECT_MESSAGE_POLLS)
                .setAudioModuleConfig(new AudioModuleConfig().withDaveSessionFactory(new JDaveSessionFactory()))
                .build();

        EventHandler.registerEvents(jda, "com.Events");
        CommandHandler.registerCommands("com.Commands");

        // Kill every FFmpeg child and stop the audio pools when the JVM goes
        // down. Without this, an abrupt stop leaves orphaned ffmpeg processes
        // on the host holding the voice streams open.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutting down audio pipeline");

            try {
                Queues.shutdownAll();
            } catch (Exception e) {
                logger.warn("Error stopping the queues", e);
            }

            AudioExecutors.shutdown();
        }, "audio-shutdown"));

        // Audio threads and FFmpeg processes must not outlive the JVM.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutting down audio executors");

            try {
                Queues.shutdownAll();
            } catch (Exception e) {
                logger.warn("Error stopping queues on shutdown", e);
            }

            AudioExecutors.shutdown();
        }, "audio-shutdown"));

        try {
            PublicIPFinder.getPublicIP(agrs);

            String ip = PublicIPFinder.ipAddress;

            logger.info(Color.print("GREEN", "Public IP: " + ip));
        } catch (Exception e) {
            logger.error(Color.print("RED", "Error getting public IP: " + e.getMessage()));

            return;
        }

        try {
            Redis.connect();

            YoutubeUtils.jda = jda;
            YoutubeUtils.createService();

            logger.info(Color.print("GREEN", "Youtube service created"));

            BotApi.API(jda);
        } catch (Exception e) {
            logger.error(Color.print("RED", "Error creating youtube service"));
        }

        try {
            jda.awaitReady();
        } catch (InterruptedException e) {
            logger.error(Color.print("RED", "Error waiting for JDA to be ready: " + e.getMessage()));
        }
    }
}