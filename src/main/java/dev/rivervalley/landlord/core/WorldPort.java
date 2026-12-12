package dev.rivervalley.landlord.core;

import java.util.*;

/** Main-thread bridge. During a step, the same container must return the same Stock instance. */
public interface WorldPort {
    Stock stock(Pos pos);
    boolean withinBorder(Pos.Chunk chunk);
    boolean bed(Pos pos);
    boolean nearby(UUID lord, Pos pos);
    int waterDrop(Pos hub); // -1 when no continuous flow
    boolean wind(Pos hub);
    boolean steamWater(Pos hub);
    String block(Pos pos); // item-like name; "air", "wheat", "carrots", etc.
    int age(Pos pos);
    void setBlock(Pos pos, String block, int age);
    List<Pos> ores(Pos.Chunk chunk, String type);
    Pos surface(Pos pos);
    void tell(UUID lord, String text);
    default void cue(UUID lord, Cue cue) {}

    /** Called before a new logical step, allowing snapshots to be refreshed. */
    void refresh();
}
