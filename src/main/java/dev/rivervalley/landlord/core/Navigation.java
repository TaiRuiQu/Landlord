package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.CombatPort.Point;

/** Straight walking is the normal case. Only when blocked, search a bounded number of
 * nearby walkable cells. A displacement (knockback) always uses step, never a detour. */
final class Navigation {
    private Navigation() {}
    private record Tile(Point point, Tile parent, double spent, double remaining, int sequence) {
        double priority() { return spent+remaining; }
    }

    static Point walk(CombatPort world,Point from,Point goal,int climb,Point center) {
        double speed=climb==3?3:2;
        Point end=from.towards(goal,speed);
        Point direct=world.step(from,end,climb);
        if (direct.flat2(end)<1e-6 && direct.flat2(center)<=1024) return direct;
        var open=new PriorityQueue<>(Comparator.comparingDouble(Tile::priority)
                .thenComparingDouble(Tile::remaining).thenComparingInt(Tile::sequence));
        Map<Pos,Double> cost=new HashMap<>();
        Tile root=new Tile(from,null,0,estimate(from,goal),0),best=root;
        open.add(root);
        cost.put(from.block(),0d);
        int sequence=1;
        for (int visited=0;visited<96 && !open.isEmpty();visited++) {
            Tile tile=open.remove();
            Point p=tile.point;
            Pos cell=p.block();
            if (tile.spent>cost.get(cell)) continue;
            if (tile.remaining<best.remaining) best=tile;
            if (tile.remaining<0.75) break;
            for (int direction=0;direction<4;direction++) {
                Point step=Point.at(cell.local(direction,1,0));
                if (step.flat2(center)>1024) continue;
                Point q=world.step(p,step,climb);
                if (q.flat2(step)>1e-6) continue;
                double tentative=tile.spent+p.distance(q);
                if (cost.getOrDefault(q.block(),Double.POSITIVE_INFINITY)<=tentative) continue;
                cost.put(q.block(),tentative);
                open.add(new Tile(q,tile,tentative,estimate(q,goal),sequence++));
            }
        }
        // Travel only as far as this second allows. Check the shortcut to avoid clipping corners.
        for (Tile next=best;next.parent!=null;next=next.parent) {
            if (next.point.flat2(from)>speed*speed) continue;
            Point step=world.step(from,next.point,climb);
            if (step.distance(next.point)<0.01) return step;
        }
        return direct.flat2(center)<=1024?direct:from;
    }

    private static double estimate(Point pos,Point goal) {
        return Math.abs(pos.x()-goal.x())+Math.abs(pos.z()-goal.z())+0.25*Math.abs(pos.y()-goal.y());
    }
}
