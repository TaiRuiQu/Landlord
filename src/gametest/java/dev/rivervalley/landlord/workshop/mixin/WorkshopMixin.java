package dev.rivervalley.landlord.workshop.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.rivervalley.landlord.workshop.Workshop;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.*;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelDataAndDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** Build-only adapter for generating a normal survival save with the headless test runtime. */
@Mixin(GameTestServer.class)
abstract class WorkshopMixin {
    @Shadow private MultipleTestTracker testTracker;
    @Unique private static volatile LevelStorageSource.LevelStorageAccess landlord$check;

    // GameTestServer normally supplies a new set of rules to MinecraftServer even if
    // game_rules.dat exists. Leave that parameter empty for existing-world checks.
    @ModifyExpressionValue(method="<init>",at=@At(value="INVOKE",
            target="Ljava/util/Optional;of(Ljava/lang/Object;)Ljava/util/Optional;"))
    private static Optional<GameRules> landlord$keepSavedRules(Optional<GameRules> rules) {
        return Workshop.verifyMode() ? Optional.empty() : rules;
    }

    @Inject(method="create",at=@At("HEAD"))
    private static void landlord$storage(Thread thread,LevelStorageSource.LevelStorageAccess storage,
            PackRepository packs, Optional<String> tests,boolean rotate,int repeat,
            CallbackInfoReturnable<GameTestServer> cir) {
        if (Workshop.enabled() && Workshop.verifyMode()) {
            if (!storage.hasWorldData()) throw new IllegalStateException("No starter world to verify");
            landlord$check=storage;
        }
    }

    // The vanilla test server always creates fresh, flat level data. A verification run
    // instead uses the same existing-world reader as a production server.
    @Inject(method="lambda$create$1",at=@At("HEAD"),cancellable=true)
    private static void landlord$readExisting(LevelSettings settings, WorldLoader.DataLoadContext context,
            CallbackInfoReturnable<WorldLoader.DataLoadOutput<LevelDataAndDimensions.WorldDataAndGenSettings>> cir)
            throws IOException {
        if (landlord$check==null) return;
        var tag=landlord$check.getUnfixedDataTagWithFallback();
        if (!landlord$check.fixAndGetSummaryFromTag(tag).isCompatible()) throw new IOException("Incompatible save");
        var saved=LevelStorageSource.getLevelDataAndDimensions(landlord$check,tag,WorldDataConfiguration.DEFAULT,
                context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM),context.datapackWorldRegistries());
        cir.setReturnValue(new WorldLoader.DataLoadOutput<>(saved.worldDataAndGenSettings(),
                saved.dimensions().dimensionsRegistryAccess()));
    }

    @ModifyExpressionValue(method="lambda$create$1",at=@At(value="FIELD",
            target="Lnet/minecraft/world/level/levelgen/presets/WorldPresets;FLAT_ALL_DIMENSIONS:Lnet/minecraft/resources/ResourceKey;"))
    private static ResourceKey<WorldPreset> landlord$preset(ResourceKey<WorldPreset> key) {
        return Workshop.enabled()?WorldPresets.NORMAL:key;
    }

    @ModifyExpressionValue(method="lambda$create$1",at=@At(value="FIELD",
            target="Lnet/minecraft/gametest/framework/GameTestServer;WORLD_OPTIONS:Lnet/minecraft/world/level/levelgen/WorldOptions;"))
    private static WorldOptions landlord$options(WorldOptions settings) {
        return Workshop.enabled()?new WorldOptions(Workshop.SEED,true,false):settings;
    }

    @ModifyExpressionValue(method="create",at=@At(value="NEW",target="net/minecraft/world/level/LevelSettings"))
    private static LevelSettings landlord$survival(LevelSettings settings) {
        return Workshop.enabled()?new LevelSettings(Workshop.trial()?"松风渡 · 双人试营":"河谷争矿 · 松风渡",GameType.SURVIVAL,
                LevelSettings.DifficultySettings.DEFAULT,Workshop.trial(),WorldDataConfiguration.DEFAULT):settings;
    }

    @Inject(method="tickServer",at=@At("HEAD"),cancellable=true)
    private void landlord$build(BooleanSupplier time,CallbackInfo ci) {
        if (!Workshop.enabled()) return;
        GameTestServer server=(GameTestServer)(Object)this;
        if (testTracker==null) {
            Workshop.run(server);
            testTracker=new MultipleTestTracker(List.of());
            server.halt(false);
        }
        ci.cancel();
    }
}
