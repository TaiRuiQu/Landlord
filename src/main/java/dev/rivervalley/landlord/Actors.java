package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.core.CombatPort.Point;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;
import java.util.*;

final class Actors {
    static final String TAG="landlord_actor";
    private final MinecraftWorld world;
    private final Runnable checkpoint;
    private final Map<UUID,Mob> models=new HashMap<>();
    private final Set<UUID> civilians=new HashSet<>();
    private record Travel(Point from,Point to,int start,int duration) {}
    private final Map<UUID,Travel> paths=new HashMap<>();
    private int tick;

    Actors(MinecraftWorld world,Runnable checkpoint) {
        this.world=world;
        this.checkpoint=checkpoint;
    }

    void enter(War battle) {
        Map<UUID,String> journal=new LinkedHashMap<>();
        try {
            for (War.Side side : List.of(battle.a,battle.b))
                journal.put(side.id,BattleSave.capture(world.player(side.id)));
        } catch (RuntimeException e) {
            Landlord.LOG.error("无法完整保存双方物品，已中止入场 #{}",battle.id,e);
            for (War.Side side : List.of(battle.a,battle.b)) world.tell(side.id,"无法保存战前快照，本次争夺已取消");
            battle.interrupt(world.season,world);
            return;
        }
        world.season.battleSaves.putAll(journal);
        checkpoint.run();
        for (War.Side side : List.of(battle.a,battle.b)) {
            ServerPlayer p=world.player(side.id);
            BattleSave.prepare(p);
            world.moveLord(side.id,side.base);
            world.cue(side.id,Cue.MUSTER);
            world.tell(side.id,"争夺开始 · 中心 8 格占点 · 默认 G 键发令，K 键查看战况");
        }
        update(battle);
    }

    boolean restore(ServerPlayer p) {
        String record=world.season.battleSaves.get(p.getUUID());
        if (record==null) return false;
        BattleSave.restore(p,record);
        world.season.battleSaves.remove(p.getUUID());
        return true;
    }

    void leave(War battle) {
        for (War.Side side : List.of(battle.a,battle.b)) {
            for (War.Fighter f : side.units) discard(f.id);
            ServerPlayer p=world.player(side.id);
            if (p!=null && !p.hasDisconnected() && !p.isRemoved()) {
                Network.contest(p,null);
                restore(p);
            }
        }
        checkpoint.run();
    }

    void update(War battle) {
        for (War.Side side : List.of(battle.a,battle.b)) {
            ServerPlayer p=world.player(side.id);
            if (p!=null) {
                p.setHealth(Math.max(1,side.hp));
                p.clearFire();
                p.setTicksFrozen(0);
                p.setAirSupply(p.getMaxAirSupply());
                p.removeAllEffects();
                p.getFoodData().setFoodLevel(20);
                p.getFoodData().setSaturation(20);
                String status=battle.frozen() ? "暂停 · 等待重连" : side.respawn>0 ? "返回 "+side.respawn+"秒" :
                        "余 "+Time.duration(1200-battle.elapsed)+"  生命 "+side.hp+"/30";
                if (!Network.contest(p,ContestData.of(world.season,battle,side)))
                    p.sendOverlayMessage(Component.literal("§b己 "+side.held+" §7/600  §f"+status+"  §c敌 "+battle.enemy(side).held+" §7/600"));
            }
            for (War.Fighter f : side.units) {
                if (!f.live()) { discard(f.id); continue; }
                EntityType<? extends Mob> type=switch (f.type) {
                    case ZOMBIE -> EntityTypes.ZOMBIE;
                    case SKELETON -> EntityTypes.SKELETON;
                    case SPIDER -> EntityTypes.SPIDER;
                    case CREEPER -> EntityTypes.CREEPER;
                    case WITCH -> EntityTypes.WITCH;
                };
                String label=(side==battle.a ? "§b◆ " : "§c◆ ") + world.season.realm(side.id).name +
                        " · "+f.type.title + " §f"+f.hp + (f.fuse>0 ? " §e⚠ " + f.fuse : "");
                show(f.id,type,f.pos,label,!battle.frozen());
            }
        }
        for (int radius : new int[]{8,32}) for (int i=0;i<radius*3;i++) {
            double angle=2*Math.PI*i/(radius*3);
            world.level.sendParticles(radius==8 ? ParticleTypes.END_ROD : ParticleTypes.FLAME,
                    battle.center.x()+0.5+radius*Math.cos(angle),battle.center.y()+0.8,
                    battle.center.z()+0.5+radius*Math.sin(angle),1,0,0,0,0);
        }
    }

    void residents() {
        Set<UUID> next=new HashSet<>();
        for (Realm r : world.season.realms.values()) for (Resident person : r.people) {
            Machine job=r.machines.get(person.station);
            if (job==null || !job.running || world.season.closed) continue;
            if (world.level.players().stream().noneMatch(p -> p.distanceToSqr(job.pos.x(),job.pos.y(),job.pos.z())<64*64)) continue;
            Pos at=job.pos.add(0,1,0);
            for (Pos candidate : List.of(job.local(0,1),job.local(0,-1),job.front(),job.back())) {
                if (world.block(candidate).equals("air") && world.block(candidate.add(0,1,0)).equals("air")
                        && !world.block(candidate.add(0,-1,0)).equals("air")) { at=candidate; break; }
            }
            show(person.id,EntityTypes.VILLAGER,Point.at(at),"§6"+person.name+" §7· "+job.kind.title,false);
            next.add(person.id);
        }
        for (UUID old : civilians) if (!next.contains(old)) discard(old);
        civilians.clear();
        civilians.addAll(next);
    }

    Point position(UUID id,Point expected) {
        Mob m=models.get(id);
        return m==null || m.isRemoved() ? expected : new Point(m.getX(),m.getY(),m.getZ());
    }

    void animate() {
        tick++;
        if (paths.isEmpty()) return;
        var it=paths.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next();
            Mob mob=models.get(entry.getKey());
            if (mob==null || mob.isRemoved()) { it.remove(); continue; }
            Travel path=entry.getValue();
            double t=Math.min(1,(tick-path.start)/(double)path.duration);
            Point a=path.from,b=path.to;
            // Rise before crossing the ledge and land after stepping off it.
            double vertical=b.y()>a.y()?Math.min(1,t*2):Math.max(0,t*2-1);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.setPos(a.x()+(b.x()-a.x())*t,a.y()+(b.y()-a.y())*vertical,a.z()+(b.z()-a.z())*t);
            if (t==1) it.remove();
        }
    }

    private static void face(Mob mob,double dx,double dz) {
        if (dx*dx+dz*dz<=0.01) return;
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
    }

    private void show(UUID id, EntityType<? extends Mob> type, Point pos, String name,boolean walking) {
        Mob mob=models.get(id);
        if (mob==null || mob.isRemoved()) {
            mob=type.create(world.level,EntitySpawnReason.EVENT);
            if (mob==null) return;
            mob.setUUID(id);
            mob.addTag(TAG);
            mob.setPersistenceRequired();
            mob.setNoAi(true);
            mob.setNoGravity(true);
            mob.setPermanentlyInvulnerable(true);
            mob.setSilent(true);
            mob.setCanPickUpLoot(false);
            mob.skipDropExperience();
            mob.setCustomNameVisible(true);
            mob.snapTo(pos.x(),pos.y(),pos.z());
            if (!world.level.addFreshEntity(mob)) return;
            models.put(id,mob);
        }
        double dx=pos.x()-mob.getX(), dz=pos.z()-mob.getZ();
        face(mob,dx,dz);
        mob.clearFire();
        mob.setCustomName(Component.literal(name));
        mob.setDeltaMovement(Vec3.ZERO);
        double distance=dx*dx+dz*dz;
        if (walking && distance>0.0025 && distance<=16.01 && Math.abs(pos.y()-mob.getY())<=3) {
            paths.put(id,new Travel(position(id,pos),pos,tick,distance>9.01?5:13));
        } else {
            paths.remove(id);
            mob.setPos(pos.x(),pos.y(),pos.z());
        }
    }

    void strike(UUID attacker,UUID target,Point from,Point to,boolean ranged) {
        Mob mob=models.get(attacker);
        if (mob!=null) {
            face(mob,to.x()-from.x(),to.z()-from.z());
            mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT);
        }
        ServerPlayer lord=world.player(target);
        if (lord!=null) lord.indicateDamage(from.x()-to.x(),from.z()-to.z());
        if (ranged) {
            sound(from,SoundEvents.SKELETON_SHOOT,0.42f,1.08f);
            for (int i=1;i<10;i++) {
                double u=i/10.0;
                world.level.sendParticles(ParticleTypes.CRIT,from.x()+u*(to.x()-from.x()),
                        from.y()+1.3+u*(to.y()-from.y())+u*(1-u),from.z()+u*(to.z()-from.z()),1,0,0,0,0);
            }
        } else sound(to,SoundEvents.PLAYER_ATTACK_STRONG,0.36f,0.95f);
    }

    private void sound(Point at,SoundEvent event,float volume,float pitch) {
        world.level.playSound(null,at.x(),at.y()+1,at.z(),event,SoundSource.PLAYERS,volume,pitch);
    }

    void signal(Point p, String event) {
        switch (event) {
            case "warning" -> sound(p,SoundEvents.CREEPER_PRIMED,0.65f,1.17f);
            case "burst" -> sound(p,SoundEvents.WIND_CHARGE_BURST.value(),0.72f,0.9f);
            case "heal" -> sound(p,SoundEvents.AMETHYST_BLOCK_CHIME,0.55f,1.3f);
        }
        var particle=switch (event) {
            case "warning" -> ParticleTypes.FLAME;
            case "burst" -> ParticleTypes.CLOUD;
            case "heal" -> ParticleTypes.HEART;
            default -> ParticleTypes.CRIT;
        };
        world.level.sendParticles(particle,p.x(),p.y()+1.4,p.z(),event.equals("burst")?45:8,0.4,0.4,0.4,0.06);
    }

    void discard(UUID id) {
        paths.remove(id);
        Mob old=models.remove(id);
        if (old!=null) old.discard();
    }
    void close() {
        for (UUID id : List.copyOf(models.keySet())) discard(id);
        civilians.clear();
    }
}
