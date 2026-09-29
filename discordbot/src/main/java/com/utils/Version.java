package com.utils;

public class Version {
    public static final String VERSION = "1.0.1";

    public static String markdownVersion() {
        return """
                ### Nuove Funzionalità
                - **Paginazione Completa Playlist Spotify:** Supporto al recupero completo di playlist Spotify superiori a 100 brani con gestione automatica del token di autenticazione.
                - **Inizializzazione Coda Anticipata:** Gestione preventiva della coda per abilitare l'asincronia e l'interruzione dei caricamenti massivi.

                ### Fix & Miglioramenti
                - **Cancellation & Disconnect Istantaneo:** Il comando `!dis` arresta immediatamente i task di ricerca/caricamento in background e termina il sottoprocesso FFmpeg per evitare processi orfani.
                - **Correzione Deserializzazione Cache Spotify:** Configurato TypeAdapter GSON personalizzato per consentire l'istanziazione corretta delle tracce memorizzate su Redis.
                - **Eliminazione Race Condition Vocale:** Risolta l'interruzione anticipata all'ingresso nel canale vocale durante il caricamento di playlist.
                - **Migrazione ProcessBuilder:** Sostituite le chiamate deprecate a `Runtime.exec` con `ProcessBuilder` sicuro e non bloccante.
                """;
    }
}
