package dev.rivervalley.landlord.core;

import java.util.UUID;

public final class Resident {
    public UUID id = UUID.randomUUID();
    public String name, origin;
    public long arrived, death;
    public boolean warned;
    public Role talent;
    public int[] experience = new int[Role.values().length]; // quarter-points
    public int station; // stable nation-local machine number. Zero means unassigned.

    public Resident() {}

    public Resident(String name, String origin, Role talent, long now) {
        this.name = name;
        this.origin = origin;
        this.talent = talent;
        this.arrived = now;
        this.death = now + 30L * Time.DAY;
    }

    public void train(Role role) {
        if (role != null) experience[role.ordinal()] += talent == role ? 5 : 4;
    }

    public int percent(Role role) {
        int xp = role == null ? 0 : experience[role.ordinal()];
        return xp >= 800 ? 90 : xp >= 200 ? 95 : 100;
    }

    public String skills() {
        return "农 " + experience[0]/4 + "  工 " + experience[1]/4 + "  采 " + experience[2]/4;
    }
}
