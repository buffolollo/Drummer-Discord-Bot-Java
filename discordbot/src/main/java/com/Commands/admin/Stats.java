package com.Commands.admin;

import com.functions.Resmessage;
import com.utils.Command;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

public class Stats implements Command {

    @Override
    public void execute(JDA client, MessageReceivedEvent event, String[] args) {
        com.sun.management.OperatingSystemMXBean os = (com.sun.management.OperatingSystemMXBean) ManagementFactory
                .getOperatingSystemMXBean();

        // Calcoliamo i valori in Megabyte
        long totalMb = os.getTotalMemorySize() / 1048576;
        long freeMb = os.getFreeMemorySize() / 1048576;
        long usedMb = totalMb - freeMb;
        long freeSwapMb = os.getFreeSwapSpaceSize() / 1048576;
        long committedMb = os.getCommittedVirtualMemorySize() / 1048576;

        // Calcoliamo la percentuale di utilizzo della RAM
        int memoryPercentage = (int) ((usedMb * 100) / totalMb);

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(0x006400)
                .setAuthor("System Performance", null, event.getJDA().getSelfUser().getEffectiveAvatarUrl())
                .setTitle("📊 Statistiche del Server")
                .setDescription("Stato attuale delle risorse di sistema allocate per il bot.")

                // Campo 1: RAM Totale e Usata con percentuale
                .addField("🖥️ Utilizzo RAM",
                        Objects.requireNonNull(String.format("**%d MB** / %d MB (`%d%%`)", usedMb, totalMb, memoryPercentage)),
                        false)

                // Campo 2 e 3: Swap e Virtual Memory affiancati
                .addField("⚙️ Swap Disponibile",
                        Objects.requireNonNull(String.format("**%d MB**", freeSwapMb)),
                        true)
                .addField("🗂️ JVM Virtual Memory",
                        Objects.requireNonNull(String.format("**%d MB**", committedMb)),
                        true)

                // Footer con chi ha richiesto le info e orario
                .setFooter("Richiesto da " + event.getAuthor().getName(), event.getAuthor().getEffectiveAvatarUrl())
                .setTimestamp(Instant.now());

        Resmessage.send(event, embed);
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
        return "stats";
    }

    @Override
    public boolean isID() {
        return true;
    }

    @Override
    public String getDescription() {
        return "Show bot stats";
    }

    @Override
    public List<String> getAliases() {
        return null;
    }
}