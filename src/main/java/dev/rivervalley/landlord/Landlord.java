package dev.rivervalley.landlord;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.rivervalley.landlord.core.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class Landlord implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("landlord");
    private static final Map<MinecraftServer,Game> LIVE=new ConcurrentHashMap<>();

    public static Game game(ServerPlayer player) {
        return Rule.check(LIVE.get(player.level().getServer()),"领地正在加载");
    }
    public static Game get(Level level) {
        return level instanceof ServerLevel server ? LIVE.get(server.getServer()) : null;
    }

    @Override public void onInitialize() {
        Content.register();
        Network.register();
        Protection.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Game game=new Game(server);
            LIVE.put(server,game);
            game.ready();
            LOG.info("Landlord 第 {} 季 · 第 {} 天 · {} 国",game.season.number,game.season.day(),game.season.realms.size());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Game game=LIVE.get(server);
            if (game!=null) game.shutdown();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(LIVE::remove);
        ServerLifecycleEvents.AFTER_SAVE.register((server,flush,force)->{
            Game game=LIVE.get(server);
            if (game!=null) game.save();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Game game=LIVE.get(server);
            if (game!=null) game.tick();
        });
        ServerPlayConnectionEvents.JOIN.register((listener,sender,server)-> {
            Game game=LIVE.get(server);
            if (game!=null) game.join(listener.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener,server)->{
            Game game=LIVE.get(server);
            if (game!=null) game.quit(listener.player);
        });
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player,from,to)->{
            if (to.dimension()==Level.NETHER && get(to)!=null) game(player).nether(player);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher,registries,environment)->{
            for (String name : List.of("ll","landlord")) {
                var root=Commands.literal(name).executes(ctx -> {
                    ServerPlayer p=ctx.getSource().getPlayerOrException();
                    game(p).open(p,"home");
                    return 1;
                });
                for (String route : List.of("map","people","research","works","report","build","war","mines","trade","rank","history","help","land","start")) {
                    root.then(Commands.literal(route).executes(ctx->{
                        ServerPlayer p=ctx.getSource().getPlayerOrException();
                        game(p).open(p,route);
                        return 1;
                    }));
                }
                dispatcher.register(root);
            }
            dispatcher.register(Commands.literal("lladmin").requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
                .then(Commands.literal("speed").then(Commands.argument("rate",IntegerArgumentType.integer(1,3600)).executes(ctx->{
                    Game g=LIVE.get(ctx.getSource().getServer());
                    g.beforeAction();
                    g.speed=IntegerArgumentType.getInteger(ctx,"rate");
                    ctx.getSource().sendSuccess(()->Component.literal("河谷测试时钟 ×"+g.speed+" · 重启后恢复 ×1"),true);
                    return 1;
                })))
                .then(Commands.literal("advance").then(Commands.argument("seconds",IntegerArgumentType.integer(1,Time.DAY*94)).executes(ctx->{
                    Game g=LIVE.get(ctx.getSource().getServer());
                    g.beforeAction();
                    g.advance(IntegerArgumentType.getInteger(ctx,"seconds"));
                    g.checkpoint();
                    ctx.getSource().sendSuccess(()->Component.literal("已推进到赛季第 "+g.season.day()+" 天"),true);
                    return 1;
                })))
                .then(Commands.literal("next").then(Commands.argument("technologies",StringArgumentType.greedyString()).executes(ctx->{
                    Game g=LIVE.get(ctx.getSource().getServer());
                    g.beforeAction();
                    try {
                        var choices=Arrays.stream(StringArgumentType.getString(ctx,"technologies").strip()
                                        .toUpperCase(Locale.ROOT).split("[,，\\s]+")).map(Tech::valueOf).toList();
                        var file=g.archive.handoff(g.season,choices);
                        ctx.getSource().sendSuccess(()->Component.literal("下季资格包已生成 · "+file+
                                " · 解压到新地图根目录，旧世界保持原样"),false);
                        return 1;
                    } catch (Rule denied) {
                        ctx.getSource().sendFailure(Component.literal(denied.getMessage()));
                    } catch (IllegalArgumentException invalid) {
                        ctx.getSource().sendFailure(Component.literal("请输入三个不同科技编号，如 A01 B01 C01"));
                    }
                    return 0;
                })))
                .then(Commands.literal("export").executes(ctx->{
                    Game g=LIVE.get(ctx.getSource().getServer());
                    g.beforeAction();
                    g.archive.export(g.season);
                    ctx.getSource().sendSuccess(()->Component.literal("已导出世界 data/landlord 下的排名、国史和试玩报表"),false);
                    return 1;
                })));
        });
    }
}
