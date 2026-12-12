package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.CombatPort.Point;
import static dev.rivervalley.landlord.core.War.*;
import static dev.rivervalley.landlord.core.Rule.*;

/** A one-second authoritative combat simulation, separate from vanilla loot, effects and damage. */
public final class Combat {
    private Combat() {}
    private record Target(Side side, Fighter fighter) {
        Point pos() { return fighter==null ? side.last : fighter.pos; }
        boolean alive() { return fighter==null ? side.respawn==0 && side.hp>0 : fighter.live(); }
        UUID id() { return fighter==null ? side.id : fighter.id; }
        void damage(CombatPort w, int n,Point impact) {
            w.signal(impact,"hit");
            if (fighter!=null) fighter.hp = Math.max(0,fighter.hp-n);
            else {
                side.hp = Math.max(0,side.hp-n);
                if (side.hp==0) {
                    side.respawn=15;
                    w.moveLord(side.id,side.base);
                    side.last=side.base;
                    w.tell(side.id,"倒地 · 15 秒后从起点返回");
                }
            }
        }

        void push(CombatPort w, Point origin,Point center) {
            Point start=pos();
            if (start.flat2(origin)<0.000001) origin=new Point(start.x()+1,start.y(),start.z());
            Point dest = start.towards(origin,-4);
            if (dest.flat2(center)>1024) dest=center.towards(dest,31.99);
            Point pushed = w.step(start,dest,1);
            if (fighter!=null) fighter.pos = pushed;
            else {
                side.last = pushed;
                w.moveLord(side.id,pushed);
            }
        }
    }

    public static void command(War battle, UUID owner, Command order, Point at) {
        Side side = battle.side(owner);
        require(battle.active && !battle.frozen() && side.respawn==0,"当前不能发令");
        if (order==Command.GUARD || order==Command.RALLY) {
            require(at != null && at.flat2(Point.at(battle.center))<=32*32,"请指定战区内的位置");
            side.anchor=at;
        }
        if (order==Command.RETREAT) for (Fighter f : side.units) if (f.live()) f.withdrawn=true;
        side.command=order;
    }

    public static boolean attack(War war, CombatPort w, UUID who, UUID target) {
        if (!war.active || war.frozen() || !war.involves(who)) return false;
        Side t = war.side(who);
        if (t.respawn>0 || t.hitAt>=war.elapsed) return false;
        Point from=w.lord(who);
        if (from==null || from.flat2(Point.at(war.center))>1024) return false;
        for (Target enemy : targets(war.enemy(t))) {
            if (!enemy.id().equals(target) || !enemy.alive()) continue;
            Point to=enemy.fighter==null?w.lord(target):w.fighter(target,enemy.pos());
            if (to==null || to.flat2(Point.at(war.center))>1024 || from.distance(to)>3.5 || !w.visible(from,to)) return false;
            w.strike(who,target,from,to,false);
            enemy.damage(w,3,to);
            t.hitAt=war.elapsed;
            return true;
        }
        return false;
    }

    private static List<Target> targets(Side side) {
        List<Target> enemies = new ArrayList<>();
        if (side.respawn==0) enemies.add(new Target(side,null));
        for (Fighter f : side.units) if (f.live()) enemies.add(new Target(side,f));
        return enemies;
    }

    private static boolean occupies(Side side, Point center) {
        for (Target target : targets(side)) if (target.pos().distance(center)<=8) return true;
        return false;
    }

    public static int control(War battle,Side owner) {
        Point center=Point.at(battle.center);
        boolean us=occupies(owner,center),them=occupies(battle.enemy(owner),center);
        return us ? (them?2:1) : (them?-1:0);
    }

    static void tick(War battle, CombatPort w) {
        Point center=Point.at(battle.center);
        for (Side side : List.of(battle.a,battle.b)) {
            Point here=w.lord(side.id);
            if (side.respawn>0) {
                if (--side.respawn==0) side.hp=30;
                here=side.base;
                w.moveLord(side.id,here);
            }
            if (here==null || here.flat2(center)>1024 || Math.abs(here.y()-center.y())>48) {
                here=side.last;
                w.moveLord(side.id,here);
            }
            side.last=here;
        }
        // Alternate initiative so that identical troops do not always favour the applicant.
        Side first = battle.elapsed%2==0 ? battle.a : battle.b;
        for (Side side : List.of(first,battle.enemy(first))) {
            for (Fighter f : side.units) if (f.live()) act(battle,w,side,f);
        }
        int control=control(battle,battle.a);
        if (control==1) battle.a.held++;
        if (control==-1) battle.b.held++;
    }

    private static void act(War war, CombatPort w, Side side, Fighter f) {
        if (f.cooldown>0) f.cooldown--;
        Point anchor = side.command==Command.FOLLOW ? side.last : side.anchor;
        if (f.fuse>0) {
            if (--f.fuse==0) {
                for (Target enemy : targets(war.enemy(side)))
                    if (f.pos.distance(enemy.pos())<=4) enemy.push(w,f.pos,Point.at(war.center));
                w.signal(f.pos,"burst");
                f.hp=0;
            } else w.signal(f.pos,"warning");
            return;
        }
        if (side.command==Command.RALLY) {
            move(war,w,f,formation(war,side,f,anchor));
            return;
        }
        if (f.type==Unit.WITCH) {
            if (f.cooldown==0) {
                Fighter heal = side.units.stream().filter(friend -> friend!=f && friend.live()
                                && friend.hp<friend.type.hp && f.pos.distance(friend.pos)<=6)
                        .min(Comparator.comparingDouble(friend -> (double)friend.hp/friend.type.hp)).orElse(null);
                if (heal!=null) {
                    heal.hp=Math.min(heal.type.hp,heal.hp+4);
                    f.cooldown=5;
                    w.signal(heal.pos,"heal");
                }
            }
            move(war,w,f,formation(war,side,f,anchor));
            return;
        }
        double leash = side.command==Command.GUARD ? 6 : 12;
        Target target=targets(war.enemy(side)).stream()
                .filter(e -> e.pos().distance(anchor)<=leash && (f.type!=Unit.SKELETON || w.visible(f.pos,e.pos())))
                .min(Comparator.comparingDouble(e -> e.pos().distance(f.pos))).orElse(null);
        if (target==null || f.pos.distance(anchor)>leash+1) {
            Point slot=formation(war,side,f,anchor);
            if (side.command==Command.GUARD || f.pos.flat2(slot)>(side.units.size()==1?3.24:1.15)) move(war,w,f,slot);
            return;
        }
        double dist=f.pos.distance(target.pos());
        if (dist>(f.type==Unit.SKELETON ? 10 : 2) || !w.visible(f.pos,target.pos())) {
            move(war,w,f,target.pos());
            return;
        }
        if (f.type==Unit.CREEPER) {
            f.fuse=2;
            w.signal(f.pos,"warning");
            return;
        }
        if (f.cooldown>0 || (f.type==Unit.SKELETON && dist<=3)) return;
        w.strike(f.id,target.id(),f.pos,target.pos(),f.type==Unit.SKELETON);
        target.damage(w,switch (f.type) { case SKELETON -> 4; case SPIDER -> 2; default -> 3; },target.pos());
        f.cooldown=2;
    }

    /** Keep the centre clear when following the lord. Guard and rally put the first soldier on the mark. */
    private static Point formation(War war, Side side, Fighter f, Point anchor) {
        int i=side.units.indexOf(f);
        boolean follow=side.command==Command.FOLLOW;
        if (!follow && i==0) return anchor;
        double angle=(follow?0.25+i/6.0:(i-1)/5.0)*2*Math.PI;
        double sign=side==war.a?-1:1;
        Point slot=new Point(anchor.x()+sign*1.7*Math.cos(angle),anchor.y(),anchor.z()+1.7*Math.sin(angle));
        return slot.flat2(Point.at(war.center))<=1024?slot:anchor;
    }

    private static void move(War war, CombatPort w, Fighter f, Point goal) {
        if (f.pos.flat2(goal)<0.48) return;
        Point next=w.walk(f.pos,goal,f.type==Unit.SPIDER ? 3 : 1,Point.at(war.center));
        if (next.flat2(Point.at(war.center))<=1024) f.pos=next;
    }
}
