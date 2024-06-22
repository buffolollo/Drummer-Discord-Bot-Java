package com.Commands;

import com.utils.CommandExecutor;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Ping extends CommandExecutor {
    public Ping() {
        super.voice = false;
        super.queue = false;
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        // calculate the ping and api latency
        long gatewayPing = client.getGatewayPing();

        long time = System.currentTimeMillis();
        client.getRestPing().queue(pingTime -> {
            long latency = System.currentTimeMillis() - time;
            event.getChannel().sendMessage(
                    "Gateway ping: " + gatewayPing + "ms\nAPI ping: " + pingTime + "ms\nLatency: " + latency + "ms")
                    .queue();
        }, failure -> {
            event.getChannel().sendMessage("Gateway ping: " + gatewayPing + "ms\nAPI ping: Failed\nLatency: Failed")
                    .queue();
        });
    }
}
