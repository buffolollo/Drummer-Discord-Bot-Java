package com.Commands.utils;

import com.utils.Command;
import com.utils.CommandHandler;
import com.utils.Config;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Help implements Command {

    /** Discord allows at most 25 fields per embed; stay safely below it. */
    private static final int FIELDS_PER_EMBED = 20;

    /** Discord rejects embeds over 6000 characters in total. */
    private static final int MAX_EMBED_CHARS = 5000;

    /** Discord rejects field values over 1024 characters. */
    private static final int MAX_FIELD_CHARS = 1024;

    private static final int COLOR = 0x5865F2;

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        // getCommands() holds one entry per name AND per alias pointing at the
        // same Command, which is what made every aliased command show up
        // several times. getCommandsUnique() collapses those by command name;
        // the putIfAbsent below is a second guard in case two classes ever
        // claim the same name.
        List<Command> visible = visibleCommands(event);

        if (args.length >= 1 && !args[0].isBlank()) {
            String query = args[0].toLowerCase(Locale.ROOT);

            String category = categoryFromQuery(query);

            if (category != null) {
                sendCategory(event, category, filterByCategory(visible, category), visible.size(), true);

                return;
            }

            Command command = CommandHandler.getCommand(query);

            if (command == null || !isVisible(command, event)) {
                event.getChannel()
                        .sendMessage("❌ Command `" + Config.BOT_PREFIX + query
                                + "` not found. Use `" + Config.BOT_PREFIX + "help` to see all commands.")
                        .queue();

                return;
            }

            event.getChannel().sendMessageEmbeds(createDetailEmbed(command).build()).queue();

            return;
        }

        for (String category : List.of("music")) {
            List<Command> commands = filterByCategory(visible, category);

            if (!commands.isEmpty()) {
                sendCategory(event, category, commands, visible.size(), false);
            }
        }
    }

    /**
     * @return every music command the requester may use, deduplicated by name
     *         and sorted alphabetically; owner-only commands are only included
     *         for the bot owner, and non-music commands are never included
     */
    private List<Command> visibleCommands(MessageReceivedEvent event) {
        Map<String, Command> unique = new LinkedHashMap<>();

        for (Command command : CommandHandler.getCommandsUnique().values()) {
            if (command == null || command.getName() == null || command.getName().isBlank()) {
                continue;
            }

            if (!isVisible(command, event)) {
                continue;
            }

            unique.putIfAbsent(command.getName().toLowerCase(Locale.ROOT), command);
        }

        List<Command> commands = new ArrayList<>(unique.values());
        commands.sort(Comparator.comparing(c -> c.getName().toLowerCase(Locale.ROOT)));

        return commands;
    }

    private boolean isVisible(Command command, MessageReceivedEvent event) {
        // Only music commands are listed in help; admin and utility
        // commands are never shown, not even to the owner.
        if (!"music".equals(categoryOf(command))) {
            return false;
        }

        if (isOwner(event)) {
            return true;
        }

        if (command.isID()) {
            return false;
        }

        if (command.isAdmin()) {
            var member = event.getMember();
            return member != null && member.hasPermission(Permission.ADMINISTRATOR);
        }

        return true;
    }

    private boolean isOwner(MessageReceivedEvent event) {
        return event.getAuthor().getId().equals(Config.BOT_OWNER_ID);
    }

    private List<Command> filterByCategory(List<Command> commands, String category) {
        List<Command> filtered = new ArrayList<>();

        for (Command command : commands) {
            if (category.equals(categoryOf(command))) {
                filtered.add(command);
            }
        }

        return filtered;
    }

    /**
     * Sends one category, starting a new embed whenever the field count or the
     * character budget would be exceeded.
     *
     * @param totalCommands total visible commands, shown in the footer
     * @param firstEmbedHint true (single-category view) to include usage hints
     *                       in the description of the first embed
     */
    private void sendCategory(MessageReceivedEvent event, String category, List<Command> commands,
            int totalCommands, boolean firstEmbedHint) {
        if (commands.isEmpty()) {
            event.getChannel()
                    .sendMessage("No commands in this category are available to you. Use `"
                            + Config.BOT_PREFIX + "help` to see all commands.")
                    .queue();

            return;
        }

        EmbedBuilder embed = createBaseEmbed(category, firstEmbedHint);
        embed.setFooter(totalCommands + " commands available • " + Config.BOT_PREFIX + "help <command> for details", null);
        int fieldCount = 0;
        int chars = 0;

        for (Command command : commands) {
            String name = fieldName(command);
            String value = fieldValue(command);

            if (fieldCount > 0 && (fieldCount >= FIELDS_PER_EMBED || chars + name.length() + value.length() > MAX_EMBED_CHARS)) {
                event.getChannel().sendMessageEmbeds(embed.build()).queue();
                embed = createBaseEmbed(category, false);
                embed.setFooter(totalCommands + " commands available • " + Config.BOT_PREFIX + "help <command> for details", null);
                fieldCount = 0;
                chars = 0;
            }

            embed.addField(Objects.requireNonNull(name), Objects.requireNonNull(value), false);
            fieldCount++;
            chars += name.length() + value.length();
        }

        if (fieldCount > 0) {
            event.getChannel().sendMessageEmbeds(embed.build()).queue();
        }
    }

    private EmbedBuilder createBaseEmbed(String category, boolean withHints) {
        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle(categoryTitle(category));
        embed.setColor(COLOR);

        String description = "Prefix: `" + Config.BOT_PREFIX + "`";

        if (withHints) {
            description += "\nUse `" + Config.BOT_PREFIX + "help <command>` to see details about a single command.";
        }

        embed.setDescription(description);

        return embed;
    }

    private EmbedBuilder createDetailEmbed(Command command) {
        String category = categoryOf(command);
        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle(Config.BOT_PREFIX + command.getName());
        embed.setColor(COLOR);
        embed.setDescription(descriptionOf(command));
        embed.addField("📂 Category", Objects.requireNonNull(categoryTitle(category)), false);

        List<String> aliases = aliasesOf(command);

        if (!aliases.isEmpty()) {
            embed.addField("🔗 Aliases", Objects.requireNonNull(aliases.stream().map(a -> "`" + a + "`").reduce((a, b) -> a + ", " + b).orElse("")), false);
        }

        embed.addField("⚙️ Requirements", Objects.requireNonNull(requirementsOf(command)), false);
        embed.setFooter("Use " + Config.BOT_PREFIX + "help to see all commands.", null);

        return embed;
    }

    private String fieldName(Command command) {
        return "`" + Config.BOT_PREFIX + command.getName() + "`" + (command.isID() ? " 🔒" : "");
    }

    private String fieldValue(Command command) {
        StringBuilder value = new StringBuilder(descriptionOf(command));
        List<String> aliases = aliasesOf(command);

        if (!aliases.isEmpty()) {
            value.append("\n**Aliases:** ");

            for (int i = 0; i < aliases.size(); i++) {
                if (i > 0) {
                    value.append(", ");
                }

                value.append("`").append(aliases.get(i)).append("`");
            }
        }

        String text = value.toString();

        return text.length() > MAX_FIELD_CHARS ? text.substring(0, MAX_FIELD_CHARS - 3) + "..." : text;
    }

    private String descriptionOf(Command command) {
        String description = command.getDescription();

        return (description == null || description.isBlank()) ? "No description available." : description;
    }

    /** @return aliases without duplicates and without the command's own name */
    private List<String> aliasesOf(Command command) {
        List<String> aliases = new ArrayList<>();

        if (command.getAliases() == null) {
            return aliases;
        }

        LinkedHashSet<String> unique = new LinkedHashSet<>();

        for (String alias : command.getAliases()) {
            if (alias == null || alias.isBlank() || alias.equalsIgnoreCase(command.getName())) {
                continue;
            }

            unique.add(alias);
        }

        aliases.addAll(unique);

        return aliases;
    }

    private String requirementsOf(Command command) {
        List<String> requirements = new ArrayList<>();

        if (command.needVoice()) {
            requirements.add("🎧 Must be in a voice channel");
        }

        if (command.needQueue()) {
            requirements.add("🎵 Requires an active queue / now playing");
        }

        if (command.isAdmin()) {
            requirements.add("👑 Administrator permission");
        }

        if (command.isID()) {
            requirements.add("🔒 Bot owner only");
        }

        return requirements.isEmpty() ? "✅ Usable anywhere" : String.join("\n", requirements);
    }

    private static String categoryOf(Command command) {
        String packageName = command.getClass().getPackageName();

        if (packageName.endsWith(".music")) {
            return "music";
        }

        if (packageName.endsWith(".admin")) {
            return "admin";
        }

        return "utils";
    }

    private static String categoryFromQuery(String query) {
        return switch (query) {
            case "music" -> "music";
            default -> null;
        };
    }

    private static String categoryTitle(String category) {
        return switch (category) {
            case "music" -> "🎵 Music Commands";
            default -> "🛠️ Utility Commands";
        };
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
        return "help";
    }

    @Override
    public String getDescription() {
        return "Displays all available commands, or details about one command with `!help <command>`.";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}
