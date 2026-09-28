package com.utils;

public class Version {
    public static final String VERSION = "1.0.0";

    public static String markdownVersion() {
        return """
                # Release v1.0.0

                ### Nuove Funzionalità
                - Sistema di filtri audio avanzato tramite FFmpeg (8D, Bassboost, Vaporwave, Nightcore, ecc.).
                - Caching delle ricerche e degli stream con Redis (JedisPool).
                - Supporto per la riproduzione di link YouTube, Spotify, tracce allegate e stream diretti.

                ### Fix & Miglioramenti
                - Meccanismo di auto-recovery e retry quando lo stream URL di YouTube scade.
                - Correzione della gestione del tempo e dell'offset audio durante il cambio filtri e volume.
                - Gestione automatica e sicura delle disconnessioni dal canale vocale.
                """;
    }
}
