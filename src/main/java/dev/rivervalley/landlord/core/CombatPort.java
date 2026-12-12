package dev.rivervalley.landlord.core;

import java.util.UUID;

/** Physical effects of a contest. All damage, timers and unit state belong to the game rules. */
public interface CombatPort extends WorldPort {
    record Point(double x, double y, double z) {
        public static Point at(Pos p) { return new Point(p.x()+0.5,p.y(),p.z()+0.5); }
        public Pos block() { return new Pos((int)Math.floor(x),(int)Math.floor(y),(int)Math.floor(z)); }
        public double distance(Point p) { return Math.sqrt(flat2(p)+(y-p.y)*(y-p.y)); }
        public double flat2(Point p) { return (x-p.x)*(x-p.x)+(z-p.z)*(z-p.z); }
        public Point towards(Point p, double limit) {
            double distance = Math.sqrt(flat2(p));
            if (distance < 0.001) return this;
            double k = Math.min(distance,limit)/distance;
            return new Point(x + (p.x-x)*k,y,z + (p.z-z)*k);
        }
    }

    default boolean ready(UUID id) { return true; }
    void enter(War war);
    void leave(War war);
    void refreshBattle(War war);
    Point lord(UUID owner);
    void moveLord(UUID owner, Point pos);
    Point step(Point from, Point to, int climb);
    default Point walk(Point from, Point goal, int climb, Point center) {
        return Navigation.walk(this,from,goal,climb,center);
    }
    default Point fighter(UUID id,Point expected) { return expected; }
    default void strike(UUID attacker,UUID target,Point from,Point to,boolean ranged) {}
    boolean visible(Point from, Point to);
    void signal(Point point, String event);
}
