package com.Events;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceDeafenEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class QueueEvents extends ListenerAdapter {

    @SuppressWarnings("null")
    @Override
    public void onGuildVoiceUpdate(GuildVoiceUpdateEvent event) {
        if (!event.getMember().getId().equals(event.getJDA().getSelfUser().getId())) {
            return;
        }

        if ((event.getOldValue() != null) && (event.getNewValue() == null)) {
            Queue queue = Queues.getQueue(event.getGuild().getId());

            if (queue == null) {
                return;
            }

            EmbedBuilder embed = new EmbedBuilder()
                    .setDescription("**" + event.getJDA().getSelfUser().getName()
                            + " was disconnected manually, stopping the music!**")
                    .setColor(0x006400);

            queue.getNotifier().sendEmbed(embed);

            // the bot was moved/kicked out of voice: stop everything cleanly
            queue.shutdown();

            Queues.removeQueue(event.getGuild().getId(), queue);
        } else if ((event.getOldValue() == null) && (event.getNewValue() != null)) {
            try {
                event.getMember().deafen(true).queue();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @SuppressWarnings("null")
    public void onGuildVoiceDeafen(GuildVoiceDeafenEvent event) {
        if (event.getMember().getId().equals(event.getJDA().getSelfUser().getId())) {

            if (!event.getMember().getVoiceState().inAudioChannel()) {
                return;
            }

            if (!event.isDeafened()) {
                try {
                    event.getMember().deafen(true).queue();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }
}
