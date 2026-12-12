package dev.rivervalley.landlord.core;

import java.util.Locale;

/** A local interface cue. No other players hear a lord's private notifications. */
public enum Cue {
    TAP(0.19f), LEAF(0.28f), ATLAS(0.33f), PIN(0.28f), SEAL(0.26f), BLOCKED(0.27f),
    TRADE(0.31f), STUDY(0.31f), MUSTER(0.37f), BANNER(0.28f);

    public final float volume;
    Cue(float volume) { this.volume=volume; }
    public String path() { return name().toLowerCase(Locale.ROOT); }
}
