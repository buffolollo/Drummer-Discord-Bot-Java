package com.Commands.music;

import com.AudioClasses.SongData;
import com.functions.Resmessage;
import com.utils.Command;
import com.utils.Redis;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nonnull;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class showRedisCache implements Command {

    private static final int PAGE_SIZE = 15;
    private static final int MAX_TITLE_LENGTH = 70;
    private static final int MAX_DESCRIPTION_LENGTH = 4000; // margine < 4096
    private static final long LISTENER_TIMEOUT_MINUTES = 5;

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        List<SongData> cachedSongs = Redis.getCachedSongs();

        if (cachedSongs.isEmpty()) {
            Resmessage.error(event, "The cache is empty! Play something to fill it.");
            return;
        }

        // --- parsing argomento (indice brano opzionale) ---
        int requestedIndex = -1;
        if (args.length > 0) {
            try {
                int parsed = Integer.parseInt(args[0]) - 1;
                if (parsed >= 0 && parsed < cachedSongs.size()) {
                    requestedIndex = parsed;
                } else {
                    Resmessage.error(event,
                            "Invalid index! Enter a number between 1 and " + cachedSongs.size());
                    return;
                }
            } catch (NumberFormatException e) {
                Resmessage.error(event, "Please enter a valid number!");
                return;
            }

            // --- riproduzione diretta se è stato chiesto un indice ---
            if (requestedIndex >= 0) {
                SongData selectedSong = cachedSongs.get(requestedIndex);
                new Play().execute(client, event, new String[] { selectedSong.getUrl() });

                return;
            }
        }

        int totalPages = getTotalPages(cachedSongs.size());
        int initialPage = requestedIndex >= 0 ? requestedIndex / PAGE_SIZE : 0;

        // --- invio embed paginato con 5 bottoni ---
        Button first = Button.secondary("cache:first", Emoji.fromUnicode("⏮"))
                .withDisabled(initialPage <= 0);
        Button prev = Button.secondary("cache:prev", Emoji.fromUnicode("◀"))
                .withDisabled(initialPage <= 0);
        Button next = Button.secondary("cache:next", Emoji.fromUnicode("▶"))
                .withDisabled(initialPage >= totalPages - 1);
        Button last = Button.secondary("cache:last", Emoji.fromUnicode("⏭"))
                .withDisabled(initialPage >= totalPages - 1);
        Button close = Button.danger("cache:close", Emoji.fromUnicode("✖"));

        event.getChannel()
                .sendMessageEmbeds(buildPageEmbed(cachedSongs, initialPage, totalPages))
                .addComponents(ActionRow.of(first, prev, next, last, close))
                .queue(message -> client.addEventListener(new CachePaginationListener(
                        client,
                        message.getIdLong(),
                        event.getAuthor().getIdLong(),
                        cachedSongs,
                        initialPage)));

    }

    // ------------------------------------------------------------------ helpers

    private static int getTotalPages(int size) {
        return Math.max(1, (size + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private static @Nonnull MessageEmbed buildPageEmbed(List<SongData> songs, int page, int totalPages) {
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, songs.size());

        StringBuilder desc = new StringBuilder();
        for (int i = start; i < end; i++) {
            desc.append("**").append(i + 1).append(".** `")
                    .append(sanitizeTitle(songs.get(i).getTitle())).append("`\n");
        }

        String description = desc.length() > MAX_DESCRIPTION_LENGTH
                ? desc.substring(0, MAX_DESCRIPTION_LENGTH) + "\n…"
                : desc.toString();

        return new EmbedBuilder()
                .setTitle("🗂️ Audio Cache")
                .setColor(0x006400)
                .setDescription(description)
                .setFooter("Page " + (page + 1) + "/" + totalPages
                        + " • " + songs.size() + " tracks • `!cache <n>` to play")
                .build();
    }

    private static String sanitizeTitle(String title) {
        if (title == null || title.isBlank())
            return "Unknown";
        title = title.replace("`", "'");
        if (title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH - 3) + "...";
        }
        return title;
    }

    // ----------------------------------------------------- listener bottoni

    private static class CachePaginationListener extends ListenerAdapter {

        private final JDA jda;
        private final long messageId;
        private final long ownerId;
        private final List<SongData> songs;
        private final int totalPages;
        private int currentPage;
        private volatile boolean closed = false;

        CachePaginationListener(JDA jda, long messageId, long ownerId,
                List<SongData> songs, int startPage) {
            this.jda = jda;
            this.messageId = messageId;
            this.ownerId = ownerId;
            this.songs = songs;
            this.currentPage = startPage;
            this.totalPages = getTotalPages(songs.size());

            CompletableFuture.delayedExecutor(LISTENER_TIMEOUT_MINUTES, TimeUnit.MINUTES)
                    .execute(this::shutdown);
        }

        private void shutdown() {
            if (closed)
                return;
            closed = true;
            jda.removeEventListener(this);
        }

        @Override
        public void onButtonInteraction(@Nonnull ButtonInteractionEvent e) {
            if (closed)
                return;
            if (e.getMessageIdLong() != messageId)
                return;
            if (!e.getComponentId().startsWith("cache:"))
                return;

            if (e.getUser().getIdLong() != ownerId) {
                e.reply("Solo chi ha eseguito il comando può navigare questa lista.")
                        .setEphemeral(true).queue();
                return;
            }

            switch (e.getComponentId().substring("cache:".length())) {
                case "first" -> {
                    currentPage = 0;
                    render(e);
                }
                case "prev" -> {
                    currentPage = Math.max(0, currentPage - 1);
                    render(e);
                }
                case "next" -> {
                    currentPage = Math.min(totalPages - 1, currentPage + 1);
                    render(e);
                }
                case "last" -> {
                    currentPage = totalPages - 1;
                    render(e);
                }
                case "close" -> {
                    // Remove the listener first so no further clicks can race the deletion.
                    shutdown();
                    // Acknowledge the interaction before deleting the message.
                    e.deferEdit().queue(
                            ignored -> e.getMessage().delete().queue(null, err -> {
                            }),
                            err -> e.getMessage().delete().queue(null, ignored -> {
                            }));
                }
                default -> {
                    // Unknown id, but still acknowledge so Discord does not show "interaction
                    // failed".
                    e.deferEdit().queue();
                }
            }
        }

        private void render(ButtonInteractionEvent e) {
            Button first = Button.secondary("cache:first", Emoji.fromUnicode("⏮"))
                    .withDisabled(currentPage <= 0);
            Button prev = Button.secondary("cache:prev", Emoji.fromUnicode("◀"))
                    .withDisabled(currentPage <= 0);
            Button next = Button.secondary("cache:next", Emoji.fromUnicode("▶"))
                    .withDisabled(currentPage >= totalPages - 1);
            Button last = Button.secondary("cache:last", Emoji.fromUnicode("⏭"))
                    .withDisabled(currentPage >= totalPages - 1);
            Button close = Button.danger("cache:close", Emoji.fromUnicode("✖"));

            e.editMessageEmbeds(buildPageEmbed(songs, currentPage, totalPages))
                    .setComponents(ActionRow.of(first, prev, next, last, close))
                    .queue();
        }
    }

    // ---------------------------------------------------------- command API

    @Override
    public boolean needQueue() {
        return false;
    }

    @Override
    public boolean needVoice() {
        return true;
    }

    @Override
    public String getName() {
        return "cache";
    }

    @Override
    public String getDescription() {
        return "Mostra i brani in cache Redis con paginazione";
    }

    @Override
    public List<String> getAliases() {
        return List.of("redis", "rc");
    }
}