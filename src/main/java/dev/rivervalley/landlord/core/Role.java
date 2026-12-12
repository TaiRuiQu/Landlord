package dev.rivervalley.landlord.core;

public enum Role {
    FARM("农业"), CRAFT("加工"), GATHER("采集");

    public final String title;

    Role(String title) { this.title = title; }
}
