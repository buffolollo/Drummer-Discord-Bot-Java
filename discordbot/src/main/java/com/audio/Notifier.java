package com.audio;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Output sink for playback messages ("Playing X", "No more songs", errors).
 *
 * <p>
 * Keeps {@code MyAudioSendHandler} free of any Discord/event dependency: the
 * handler received a {@code Queue} before and reached into
 * {@code queue.getMessage().getChannel()}, retaining a
 * {@link MessageReceivedEvent} forever. Now the handler only knows this
 * interface.
 *
 * <p>
 * All sends go through JDA's REST queue ({@code .queue()}), which is
 * asynchronous and safe to call from any thread.
 */
public interface Notifier {
    Logger FALLBACK_LOGGER = LogManager.getLogger(Notifier.class);

    /**
     * Sends a plain message.
     *
     * @param content message content
     */
    void send(String content);

    /**
     * Sends an embed.
     *
     * @param embed the embed to send, ignored when null
     */
    void sendEmbed(EmbedBuilder embed);

    /**
     * @return a notifier bound to the channel of the given event
     */
    static Notifier of(MessageReceivedEvent event) {
        return of(event.getChannel());
    }

    /**
     * @param channel target channel
     * @return a notifier bound to the given channel
     */
    static Notifier of(MessageChannel channel) {
        return new Notifier() {
            @Override
            public void send(String content) {
                if (channel == null || content == null) {
                    return;
                }

                channel.sendMessage(content)
                        .queue(null, error -> FALLBACK_LOGGER.warn("Failed to send notification", error));
            }

            @Override
            public void sendEmbed(EmbedBuilder embed) {
                if (channel == null || embed == null) {
                    return;
                }

                channel.sendMessageEmbeds(embed.build())
                        .queue(null, error -> FALLBACK_LOGGER.warn("Failed to send embed", error));
            }
        };
    }

    /**
     * @return a notifier that only logs, useful for tests or detached queues
     */
    static Notifier noop() {
        return new Notifier() {
            @Override
            public void send(String content) {
                FALLBACK_LOGGER.debug("{}", content);
            }

            @Override
            public void sendEmbed(EmbedBuilder embed) {
                FALLBACK_LOGGER.debug("{}", embed);
            }
        };
    }
}
