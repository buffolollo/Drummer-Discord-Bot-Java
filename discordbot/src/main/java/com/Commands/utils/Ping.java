package com.Commands.utils;

import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Ping implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        System.out.println("Ping command executed!");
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
        return "ping";
    }

    @Override
    public String getDescription() {
        return "Ping";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}
