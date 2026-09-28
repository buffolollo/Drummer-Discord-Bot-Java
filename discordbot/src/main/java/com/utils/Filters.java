package com.utils;

import com.AudioClasses.Filter;
import java.util.HashMap;
import java.util.Map;

public class Filters {
        public static final Map<String, Filter> FILTERS = new HashMap<>();

        static {
                // --- Filtri parametrici (con valore numerico di default sensato) ---
                // bassboost: guadagno in dB (es. 10.0 dB)
                addFilter(new Filter("bassboost", "bass=g=", "Boosts or cuts low frequencies", true, 10.0));

                // 8d / pulsator: cyclic rotation frequency in Hz (e.g. 0.125 Hz = 8 sec per
                // cycle)
                addFilter(new Filter("8d", "apulsator=hz=", "8D audio effect with circular panning", true, 0.125));
                addFilter(new Filter("pulsator", "apulsator=hz=", "Pans audio between left and right channels", true,
                                0.125));

                // vaporwave: slowdown / pitch factor (e.g. 0.8)
                addFilter(new Filter("vaporwave", "aresample=48000,asetrate=48000*",
                                "Slows down playback and lowers pitch",
                                true, 0.8));

                // nightcore: speedup / pitch factor (e.g. 1.25)
                addFilter(new Filter("nightcore", "aresample=48000,asetrate=48000*",
                                "Speeds up playback and raises pitch",
                                true, 1.25));

                // vibrato: modulation frequency in Hz (e.g. 4.0 Hz)
                addFilter(new Filter("vibrato", "vibrato=f=", "Modulates frequency to create a vibrato pitch wobble",
                                true, 4.0));

                // treble: gain for high frequencies in dB (e.g. 5.0 dB)
                addFilter(new Filter("treble", "treble=g=", "Boosts or cuts high frequencies", true, 5.0));

                // normalizer: gaussian filter window size (must be an odd integer, e.g. 31.0)
                addFilter(new Filter("normalizer", "dynaudnorm=g=", "Dynamically normalizes volume levels", true,
                                31.0));

                // karaoke: center channel attenuation to reduce vocals (0.0 = completely mutes
                // center)
                addFilter(new Filter("karaoke", "stereotools=mlev=", "Attenuates main vocals", true, 0.0));

                // ----------------------------------------------------------------------------
                // --- Static filters / presets (numerical value not applicable -> power = 0.0)
                // ----------------------------------------------------------------------------

                addFilter(new Filter("phaser", "aphaser=in_gain=0.4", "Phaser effect using phase-shifted waves", false,
                                0.0));
                addFilter(new Filter("tremolo", "tremolo", "Rapidly modulates volume", false, 0.0));
                addFilter(new Filter("reverse", "areverse", "Plays the track in reverse", false, 0.0));
                addFilter(new Filter("surrounding", "surround", "Simulates a multi-channel surround soundstage", false,
                                0.0));
                addFilter(new Filter("subboost", "asubboost", "Boosts sub-bass frequencies", false, 0.0));
                addFilter(new Filter("flanger", "flanger", "Classic jet-plane flanging sweep effect", false, 0.0));
                addFilter(new Filter("gate", "agate", "Noise gate that silences audio below a threshold", false, 0.0));
                addFilter(new Filter("haas", "haas", "Widens stereo image using the Haas effect delay", false, 0.0));
                addFilter(new Filter("mcompand", "mcompand", "Multi-band dynamic range compressor", false, 0.0));
                addFilter(new Filter("mono", "pan=mono|c0=.5*c0+.5*c1", "Mixes both channels into a mono track", false,
                                0.0));
                addFilter(new Filter("mstlr", "stereotools=mode=ms>lr", "Converts Mid/Side stereo matrix to Left/Right",
                                false, 0.0));
                addFilter(new Filter("mstrr", "stereotools=mode=ms>rr", "Isolates side signal from Mid/Side matrix",
                                false, 0.0));

                addFilter(new Filter("compressor", "compand=points=-80/-105|-62/-80|-15.4/-15.4|0/-12|20/-7.6",
                                "Compresses dynamic range and evens out volume peaks", false, 0.0));

                addFilter(new Filter("expander",
                                "compand=attacks=0:points=-80/-169|-54/-80|-49.5/-64.6|-41.1/-41.1|-25.8/-15|-10.8/-4.5|0/0|20/8.3",
                                "Expander to widen overall dynamic range", false, 0.0));

                addFilter(new Filter("softlimiter", "compand=attacks=0:points=-80/-80|-12.4/-12.4|-6/-8|0/-6.8|20/-2.8",
                                "Prevents clipping distortion by smoothing high peaks", false, 0.0));

                addFilter(new Filter("chorus", "chorus=0.7:0.9:55:0.4:0.25:2", "Simulates multiple voices in unison",
                                false, 0.0));
                addFilter(new Filter("chorus2d", "chorus=0.6:0.9:50|60:0.4|0.32:0.25|0.4:2|1.3",
                                "Simulates multiple voices with stereo delay offset", false, 0.0));
                addFilter(new Filter("chorus3d", "chorus=0.5:0.9:50|60|40:0.4|0.32|0.3:0.25|0.4|0.3:2|2.3|1.3",
                                "Simulates multiple voices with multi-dimensional spatial delay", false, 0.0));
                addFilter(new Filter("fadein", "afade=t=in:ss=0:d=10",
                                "Applies a 10-second volume fade-in at start", false, 0.0));
        }

        public static Map<String, Filter> getFilters() {
                return FILTERS;
        }

        private static void addFilter(Filter filter) {
                FILTERS.put(filter.getName(), filter);
        }
}
