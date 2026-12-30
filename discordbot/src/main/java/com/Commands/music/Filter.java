package com.Commands.music;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.functions.PlayStream;
import com.functions.Resmessage;
import com.utils.Command;
import com.utils.Filters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Filter implements Command {
    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        Queue queue = Queues.getQueue(event.getGuild().getId());

        // Read-only views (list, !filter current, !filter help) stay available
        // while paused; only enabling/disabling a filter is blocked below.
        EmbedBuilder embed = new EmbedBuilder();

        Map<String, com.AudioClasses.Filter> filters = Filters.getFilters();

        if (args.length == 0) {
            embed.clear();
            embed.setTitle("🎛️ Available Audio Filters");
            embed.setColor(0x5865F2);

            List<com.AudioClasses.Filter> sortedFilters = new ArrayList<>(filters.values());
            sortedFilters.sort((a, b) -> a.getName().compareTo(b.getName()));

            com.AudioClasses.Filter active = getActiveFilter(queue);

            StringBuilder parametricFilters = new StringBuilder();
            StringBuilder staticFilters = new StringBuilder();

            for (com.AudioClasses.Filter f : sortedFilters) {
                String name = f.getName();
                boolean isActive = f == active;

                if (f.isNeedPower()) {
                    // Mostra il nome e il valore consigliato tra parentesi
                    parametricFilters.append("• `").append(name).append("` *(default: ").append(f.getPower())
                            .append(")*");

                    if (isActive) {
                        parametricFilters.append(" ✅ **active (power: `").append(f.getPower()).append("`)**");
                    }

                    parametricFilters.append("\n");
                } else {
                    // Mostra semplicemente il nome del preset
                    staticFilters.append("`").append(name).append("`");

                    if (isActive) {
                        staticFilters.append(" ✅ **active**");
                    }

                    staticFilters.append("  ");
                }
            }

            embed.setDescription("Customize playback by enabling one of the following audio filters.\n\n"
                    + "**⚙️ How to use:**\n"
                    + "> `!filter <name>` to enable a preset\n"
                    + "> `!filter <name> <value>` to adjust intensity\n"
                    + "> `!filter current` to see the active filter and its power\n"
                    + "> `!filter help <name>` to get filter-specific help\n"
                    + "> `!filter off` to reset filters");

            embed.addField("🎧 Currently Active", Objects.requireNonNull(describeFilter(active)), false);

            if (parametricFilters.length() > 0) {
                embed.addField("🎚️ Adjustable Filters (Value Required)", Objects.requireNonNull(parametricFilters.toString().trim()), false);
            }

            if (staticFilters.length() > 0) {
                embed.addField("✨ Presets & Effects (No Value Required)", Objects.requireNonNull(staticFilters.toString().trim()), false);
            }

            embed.setFooter("Total filters: " + filters.size(), null);

            event.getChannel().sendMessageEmbeds(embed.build()).queue();
            return;
        }

        if (args.length < 1) {
            event.getChannel().sendMessage("⚠️ You must specify a filter name!\n"
                    + "Usage: `!filter <name>` or `!filter <name> <value>`").queue();
            return;
        }

        String selectedFilter = args[0].toLowerCase();

        if (selectedFilter.equals("off")) {
            if (queue.isPaused()) {
                event.getChannel().sendMessage("Please resume the player before changing filters!").queue();

                return;
            }

            if (queue.getPlayback() == null) {
                event.getChannel().sendMessage("Nothing is playing right now!").queue();

                return;
            }

            queue.getPlayback().setFilter(null);
            return;
        }

        if (selectedFilter.equals("current") || selectedFilter.equals("status")) {
            com.AudioClasses.Filter active = getActiveFilter(queue);

            if (active == null) {
                event.getChannel().sendMessage("🎛️ **Current filter:** none — no filter is active.").queue();
            } else if (active.isNeedPower()) {
                event.getChannel().sendMessage("🎛️ **Current filter:** `" + active.getName() + "` (power: `"
                        + active.getPower() + "`)").queue();
            } else {
                event.getChannel().sendMessage(
                        "🎛️ **Current filter:** `" + active.getName() + "` (static preset, no power value)").queue();
            }

            return;
        }

        if (selectedFilter.equals("help")) {
            String selectedFilterHelp = args.length >= 2 ? args[1].toLowerCase() : null;

            if (selectedFilterHelp == null || !filters.containsKey(selectedFilterHelp)) {
                event.getChannel().sendMessage("⚠️ Please specify a valid filter name to get help.\n"
                        + "Usage: `!filter help <name>`").queue();
                return;
            }

            com.AudioClasses.Filter filter = filters.get(selectedFilterHelp);
            com.AudioClasses.Filter active = getActiveFilter(queue);
            EmbedBuilder helpEmbed = new EmbedBuilder()
                    .setTitle("🎛️ Filter Help: " + filter.getName())
                    .setColor(0x5865F2)
                    .setDescription(filter.getDescription());

            if (filter == active) {
                helpEmbed.addField("🎧 Currently Active",
                        filter.isNeedPower()
                                ? "✅ Yes — power: `" + filter.getPower() + "`"
                                : "✅ Yes — static preset (no power value)",
                        false);
            } else {
                helpEmbed.addField("🎧 Currently Active", "No — currently active: " + describeFilter(active), false);
            }

            if (filter.isNeedPower()) {
                helpEmbed.addField("⚙️ Usage", "`!filter " + filter.getName() + " <value>`", false);
                helpEmbed.addField("💡 Default Value", "`" + filter.getPower() + "`", false);
            } else {
                helpEmbed.addField("⚙️ Usage", "`!filter " + filter.getName() + "`", false);
                helpEmbed.addField("💡 Note", "This is a static preset and does not accept numeric values.", false);
            }

            Resmessage.send(event, helpEmbed);
            return;
        }

        if (!filters.containsKey(selectedFilter)) {
            event.getChannel().sendMessage("❌ Invalid filter! Use `!filter` to see the complete list.").queue();
            return;
        }

        if (queue.isPaused()) {
            event.getChannel().sendMessage("Please resume the player before changing filters!").queue();

            return;
        }

        com.AudioClasses.Filter filter = filters.get(selectedFilter);
        double finalPower = filter.getPower();

        if (filter.isNeedPower()) {
            if (args.length >= 2) {
                try {
                    finalPower = Double.parseDouble(args[1].replace(',', '.'));
                } catch (NumberFormatException e) {
                    event.getChannel()
                            .sendMessage("⚠️ The value for **" + selectedFilter + "** must be a valid number!\n"
                                    + "Example: `!filter " + selectedFilter + " " + filter.getPower() + "`")
                            .queue();
                    return;
                }
            } else {
                event.getChannel().sendMessage("ℹ️ No value specified: using the default value (`"
                        + filter.getPower() + "`) for **" + selectedFilter + "**.").queue();
            }
        } else {
            if (args.length > 1) {
                event.getChannel()
                        .sendMessage("ℹ️ The filter **" + selectedFilter
                                + "** is a static preset and does not accept numeric values. It will be enabled normally.")
                        .queue();
            }
        }

        filter.setPower(finalPower);

        if (queue.getPlayback() == null) {
            event.getChannel().sendMessage("Nothing is playing right now!").queue();

            return;
        }

        queue.getPlayback().setFilter(filter);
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
        return Arrays.asList("fil", "f");
    }

    /**
     * @param queue the guild queue
     * @return the filter currently applied in this guild, or null if nothing is playing / no filter is active
     */
    private static com.AudioClasses.Filter getActiveFilter(Queue queue) {
        if (queue == null) {
            return null;
        }

        PlayStream playback = queue.getPlayback();

        return playback != null ? playback.getFilter() : null;
    }

    /**
     * @param active the currently active filter, may be null
     * @return human-readable "name + power" (or "none") for embeds/messages
     */
    private static String describeFilter(com.AudioClasses.Filter active) {
        if (active == null) {
            return "**None** — no filter is currently active.";
        }

        if (active.isNeedPower()) {
            return "**`" + active.getName() + "`** — power: `" + active.getPower() + "`";
        }

        return "**`" + active.getName() + "`** — static preset (no power value)";
    }
}