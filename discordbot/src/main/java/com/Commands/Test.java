package com.Commands;

import com.utils.Color;
import com.utils.Command;
import java.util.List;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Test implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        if (args.length < 1) {
            return;
        }

        String query = String.join(" ", args);

        String boldText = Color.print("GREEN", query, true);

        String otherText = Color.print("BLUE", "GREEN", query, true);

        System.out.println(Color.print("RED", query) + "| |" + boldText + "| |" + otherText);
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
        return "qwe";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}