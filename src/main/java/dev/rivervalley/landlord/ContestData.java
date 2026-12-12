package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;

/** A per-viewer scoreboard. Entity ids, inventories and opponent orders stay server-side. */
public record ContestData(int battle,String site,Pos center,String own,String enemy,boolean blue,int ours,int theirs,
                          int health,int fighters,String command,int left,int frozen,int respawn,int control) {
    public static ContestData of(Season s,War war,War.Side side) {
        var other=war.enemy(side);
        long wait=0;
        if (war.frozen()) {
            long deadline=Math.min(side.disconnected==0?Long.MAX_VALUE:side.disconnected,
                    other.disconnected==0?Long.MAX_VALUE:other.disconnected);
            wait=Math.clamp(deadline-s.now,1,120);
        }
        return new ContestData(war.id,war.label(s),war.center,s.realm(side.id).name,s.realm(other.id).name,side==war.a,
                side.held,other.held,side.hp,(int)side.units.stream().filter(War.Fighter::live).count(),side.command.title,
                1200-war.elapsed,(int)wait,side.respawn,Combat.control(war,side));
    }
}
