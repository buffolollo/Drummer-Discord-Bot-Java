
package com.buffolollo;

import com.Api.BotApi;
import com.utils.CommandHandler;
import com.utils.EventHandler;
import com.utils.Redis;
import java.util.EnumSet;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;

public class Bot {
    public static void main(String[] agrs) throws InterruptedException {
        JDA jda = JDABuilder.createDefault("OTA5NTM2MDc2MDM5ODQ3OTU4.G6JYXF.vKBIlkuIu45Sq4OlMDFHh9pqrnrhBoRIjmEPW4")
                .enableIntents(EnumSet.allOf(GatewayIntent.class))
                .build();

        Redis.connect();
        CommandHandler.registerCommands("com.Commands");
        EventHandler.registerEvents(jda, "com.Events");

        jda.awaitReady();

        BotApi.API(jda);
    }
}