
package com.buffolollo;

import com.Api.BotApi;
import com.utils.Color;
import com.utils.CommandHandler;
import com.utils.EventHandler;
import com.utils.Redis;
import com.utils.YAMLConfig;
import com.utils.YoutubeUtils;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.EnumSet;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;

public class Bot {
    public static void main(String[] agrs) throws InterruptedException {
        try {
            YAMLConfig.load();
        } catch (Exception e) {
            e.printStackTrace();

            return;
        }

        JDA jda = JDABuilder.createDefault(YAMLConfig.config.get("token").toString())
                .enableIntents(EnumSet.allOf(GatewayIntent.class))
                .build();

        EventHandler.registerEvents(jda, "com.Events");
        CommandHandler.registerCommands("com.Commands");
        Redis.connect();

        try {
            YoutubeUtils.jda = jda;
            YoutubeUtils.createService();

            System.out.println(Color.print("GREEN", "Youtube service created"));
        } catch (IOException | GeneralSecurityException e) {
            System.out.println(Color.print("RED", "Error creating youtube service"));

            e.printStackTrace();
        }

        jda.awaitReady();

        BotApi.API(jda);
    }
}