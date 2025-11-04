package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.utils.Command;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Filter implements Command {

    static HashMap<String, String> filters = new HashMap<>();

    static {
        filters.put("bassboost", "bass=g=");
        filters.put("8d", "apulsator=hz=");
        filters.put("vaporwave", "aresample=48000,asetrate=48000*");
        filters.put("nightcore", "aresample=48000,asetrate=48000*");
        filters.put("phaser", "aphaser=in_gain=0.4");
        filters.put("tremolo", "tremolo");
        filters.put("vibrato", "vibrato=f=");
        filters.put("reverse", "areverse");
        filters.put("treble", "treble=g=");
        filters.put("normalizer", "dynaudnorm=g=");
        filters.put("surrounding", "surround");
        filters.put("pulsator", "apulsator=hz=");
        filters.put("subboost", "asubboost");
        filters.put("karaoke", "stereotools=mlev=");
        filters.put("flanger", "flanger");
        filters.put("gate", "agate");
        filters.put("haas", "haas");
        filters.put("mcompand", "mcompand");
        filters.put("mono", "pan=mono|c0=.5*c0+.5*c1");
        filters.put("mstlr", "stereotools=mode=ms>lr");
        filters.put("mstrr", "stereotools=mode=ms>rr");
        filters.put("compressor", "compand=points=-80/-105|-62/-80|-15.4/-15.4|0/-12|20/-7.6");
        filters.put("expander",
                "compand=attacks=0:points=-80/-169|-54/-80|-49.5/-64.6|-41.1/-41.1|-25.8/-15|-10.8/-4.5|0/0|20/8.3");
        filters.put("softlimiter", "compand=attacks=0:points=-80/-80|-12.4/-12.4|-6/-8|0/-6.8|20/-2.8");
        filters.put("chorus", "chorus=0.7:0.9:55:0.4:0.25:2");
        filters.put("chorus2d", "chorus=0.6:0.9:50|60:0.4|0.32:0.25|0.4:2|1.3");
        filters.put("chorus3d", "chorus=0.5:0.9:50|60|40:0.4|0.32|0.3:0.25|0.4|0.3:2|2.3|1.3");
        filters.put("fadein", "afade=t=in:ss=0:d=10");
    }

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        if (queue.isPaused()) {
            event.getChannel().sendMessage("Please resume the player before seeking!").queue();

            return;
        }

        EmbedBuilder embed = new EmbedBuilder();

        if (args.length == 0) {
            embed.setTitle("All filters");

            List<String> filterNames = new ArrayList<>(filters.keySet());

            Collections.sort(filterNames);

            StringBuilder availableFilters = new StringBuilder();

            availableFilters.append("Filter list: \n\n");

            for (String filterName : filters.keySet()) {
                availableFilters.append("**").append(filterName).append("**\n");
            }

            embed.setDescription(availableFilters.toString());
            embed.setColor(0x3498DB);
            embed.setTimestamp(null);

            event.getChannel().sendMessageEmbeds(embed.build()).queue();

            return;
        }

        if (args.length < 2) {
            event.getChannel().sendMessage("Something is missing!").queue();
            event.getChannel().sendMessage("Usage: `!filter <filter name> <(int) filter power>`").queue();

            return;
        }

        String selectedFilter = args[0].toLowerCase();

        if (!filters.containsKey(selectedFilter)) {
            event.getChannel().sendMessage("Invalid filter name!").queue();

            return;
        }

        String powerArg = args[1];
        int power;

        try {
            power = Integer.parseInt(powerArg);
        } catch (NumberFormatException e) {
            event.getChannel().sendMessage("Filter power must be an integer!").queue();

            return;
        }

        queue.getAudioHandler().setFilter(filters.get(selectedFilter), power);
    }

    @Override
    public boolean needQueue() {
        return true;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "filter";
    }

    @Override
    public String getDescription() {
        return "Filters";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}