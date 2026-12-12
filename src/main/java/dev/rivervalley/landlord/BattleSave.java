package dev.rivervalley.landlord;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import java.io.*;
import java.util.*;

/** Store typed NBT (including equipment and components) before altering any player state. */
final class BattleSave {
    private BattleSave() {}

    static String capture(ServerPlayer p) {
        if (p.isSleeping()) p.stopSleepInBed(true,true);
        p.closeContainer();
        p.stopRiding();
        p.stopUsingItem();
        CompoundTag data=new CompoundTag();
        var ops=p.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Inventory bag=p.getInventory();
        List<ItemStack> slots=new ArrayList<>();
        for (int i=0;i<bag.getContainerSize();i++) slots.add(bag.getItem(i));
        data.put("slots",ItemStack.OPTIONAL_CODEC.listOf().encodeStart(ops,slots).getOrThrow());
        data.put("effects",MobEffectInstance.CODEC.listOf().encodeStart(ops,List.copyOf(p.getActiveEffects())).getOrThrow());
        data.putInt("selected",bag.getSelectedSlot());
        data.putInt("mode",p.gameMode().getId());
        data.putString("dimension",p.level().dimension().identifier().toString());
        data.putDouble("x",p.getX());
        data.putDouble("y",p.getY());
        data.putDouble("z",p.getZ());
        data.putFloat("yaw",p.getYRot());
        data.putFloat("pitch",p.getXRot());
        data.putDouble("max",p.getAttributeBaseValue(Attributes.MAX_HEALTH));
        data.putDouble("speed",p.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        data.putFloat("health",p.getHealth());
        data.putFloat("absorption",p.getAbsorptionAmount());
        data.putInt("fire",p.getRemainingFireTicks());
        data.putInt("air",p.getAirSupply());
        data.putInt("frozen",p.getTicksFrozen());
        var food=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        p.getFoodData().addAdditionalSaveData(food);
        data.put("foodData",food.buildResult());
        data.putInt("xp",p.totalExperience);
        data.putInt("levels",p.experienceLevel);
        data.putFloat("progress",p.experienceProgress);
        data.putBoolean("flying",p.getAbilities().flying);
        data.putBoolean("gliding",p.isFallFlying());
        Vec3 motion=p.getDeltaMovement();
        data.putDouble("mx",motion.x);
        data.putDouble("my",motion.y);
        data.putDouble("mz",motion.z);
        try (ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
            NbtIo.writeCompressed(data,bytes);
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static void prepare(ServerPlayer p) {
        p.closeContainer();
        p.setGameMode(GameType.ADVENTURE);
        p.getAbilities().flying=false;
        p.onUpdateAbilities();
        p.stopFallFlying();
        p.setSprinting(false);
        Inventory inv=p.getInventory();
        for (int i=0;i<inv.getContainerSize();i++) inv.setItem(i,ItemStack.EMPTY);
        p.removeAllEffects();
        p.setAbsorptionAmount(0);
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        p.setTicksFrozen(0);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
        p.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1);
        p.setHealth(30);
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.inventoryMenu.broadcastChanges();
    }

    static void restore(ServerPlayer p, String saved) {
        CompoundTag data;
        try {
            data=NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(saved)),NbtAccounter.unlimitedHeap());
        } catch (IOException e) { throw new UncheckedIOException(e); }
        var ops=p.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var items=ItemStack.OPTIONAL_CODEC.listOf().parse(ops,data.get("slots")).getOrThrow();
        var effects=MobEffectInstance.CODEC.listOf().parse(ops,data.get("effects")).getOrThrow();
        Inventory bag=p.getInventory();
        if (items.size()!=bag.getContainerSize()) throw new IllegalStateException("战前背包格数不匹配");
        var key=ResourceKey.create(Registries.DIMENSION, Identifier.parse(data.getString("dimension").orElseThrow()));
        ServerLevel home=Objects.requireNonNull(p.level().getServer().getLevel(key),"找不到战前维度");
        p.closeContainer();
        p.removeAllEffects();
        p.setGameMode(GameType.byId(data.getIntOr("mode",0)));
        for (int i=0;i<items.size();i++) bag.setItem(i,items.get(i));
        bag.setSelectedSlot(data.getIntOr("selected",0));
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(data.getDoubleOr("max",20));
        p.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(data.getDoubleOr("speed",0.1));
        for (MobEffectInstance effect : effects) p.addEffect(effect);
        p.setHealth(data.getFloatOr("health",20));
        p.setAbsorptionAmount(data.getFloatOr("absorption",0));
        p.setRemainingFireTicks(data.getIntOr("fire",0));
        p.setAirSupply(data.getIntOr("air",p.getMaxAirSupply()));
        p.setTicksFrozen(data.getIntOr("frozen",0));
        if (data.contains("foodData")) {
            p.getFoodData().readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,
                    p.registryAccess(),data.getCompoundOrEmpty("foodData")));
        } else {
            p.getFoodData().setFoodLevel(data.getIntOr("food",20));
            p.getFoodData().setSaturation(data.getFloatOr("saturation",0));
        }
        p.totalExperience=data.getIntOr("xp",0);
        p.experienceLevel=data.getIntOr("levels",0);
        p.experienceProgress=data.getFloatOr("progress",0);
        p.getAbilities().flying=data.getBooleanOr("flying",false);
        p.onUpdateAbilities();
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.teleportTo(home,data.getDoubleOr("x",0),data.getDoubleOr("y",80),data.getDoubleOr("z",0),
                Set.of(),data.getFloatOr("yaw",0),data.getFloatOr("pitch",0),true);
        if (data.getBooleanOr("gliding",false)) {
            p.startFallFlying();
            p.setDeltaMovement(data.getDoubleOr("mx",0),data.getDoubleOr("my",0),data.getDoubleOr("mz",0));
        }
        p.inventoryMenu.broadcastChanges();
    }
}
