package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import java.time.Instant;
import java.util.*;

public class ServerTests {
    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0,0.5,0),Direction.UP,pos,false);
    }

    @GameTest
    public void quarryChecksEntireFootprintBeforeExcavation(GameTestHelper h) {
        var level=h.getLevel();
        var game=Landlord.get(level);
        var axis=Content.pos(h.absolutePos(new BlockPos(3,3,3))).chunk().offset(0,-35);
        var center=game.world.surface(axis.center(0));
        var site=new Mine(5,"测试采场",Tech.A02,center);
        var local=new Season(game.season.now,center.add(1000,0,1000));
        var obstacle=Content.block(center).east(15);
        var original=level.getBlockState(obstacle);
        level.setBlockAndUpdate(obstacle,Blocks.BARREL.defaultBlockState());
        var inventory=(Container)level.getBlockEntity(obstacle);
        inventory.setItem(0,new ItemStack(Items.BREAD,27));
        var untouched=Content.block(center).west(18).below();
        var prior=level.getBlockState(untouched);
        h.assertFalse(Quarry.build(level,local,site,center),"Excavated a player barrel");
        h.assertTrue(!site.placed && level.getBlockState(untouched)==prior && level.isEmptyBlock(Content.block(center)),
                "Part of a rejected site was placed");
        h.assertTrue(level.getBlockEntity(obstacle)==inventory && inventory.getItem(0).getCount()==27,"Cargo changed");
        inventory.clearContent();
        level.setBlockAndUpdate(obstacle,original);
        h.assertTrue(Quarry.build(level,local,site,center) && site.developed && site.post.equals(center),
                "Clear ground did not accept a real quarry");
        var restored=new Mine(5,"测试采场",Tech.A02,center);
        h.assertTrue(Quarry.build(level,local,restored,center) && restored.developed && restored.post.equals(center),
                "Existing structure was not recovered after a missing season write");
        h.succeed();
    }

    @GameTest
    @SuppressWarnings("removal")
    public void foundingToFirstWorker(GameTestHelper h) {
        var level=h.getLevel();
        var player=h.makeMockServerPlayerInLevel();
        var id=player.getUUID();
        var game=Landlord.game(player);
        var hand=InteractionHand.MAIN_HAND;
        var stone=h.absolutePos(new BlockPos(2,2,2));
        var chest=stone.east();
        var bed=stone.south();
        try {
            level.setBlock(stone.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            var table=new CraftingMenu(42,player.getInventory(),ContainerLevelAccess.create(level,stone));
            var pattern=List.of(Items.GLASS,Items.DIAMOND,Items.GLASS,Items.GOLD_INGOT,Items.LODESTONE,
                    Items.GOLD_INGOT,Items.IRON_BLOCK,Items.BLAZE_POWDER,Items.IRON_BLOCK);
            for (int i=0;i<pattern.size();i++) table.getSlot(i+1).set(new ItemStack(pattern.get(i)));
            table.slotsChanged(player.getInventory());
            h.assertTrue(table.getSlot(0).getItem().isEmpty(),"Crafted before entering the Nether");
            var monument=Content.ITEMS.get(Kind.MONUMENT);
            player.setItemInHand(hand,new ItemStack(monument));
            var use=new UseOnContext(player,hand,hit(stone.below()));
            h.assertTrue(player.getMainHandItem().useOn(use)==InteractionResult.FAIL && level.isEmptyBlock(stone),
                    "A traded item bypassed the Nether requirement");
            game.nether(player);
            table.slotsChanged(player.getInventory());
            h.assertTrue(table.getSlot(0).getItem().is(monument),"No result after Nether visit");
            player.setItemInHand(hand,table.getSlot(0).getItem().copy());
            h.assertTrue(player.getMainHandItem().useOn(new UseOnContext(player,hand,hit(stone.below()))).consumesAction(),
                    "Monument placement failed");
            var r=game.season.realm(id);
            h.assertTrue(r.monument.equals(Content.pos(stone)) && r.online && !Protection.canCraft(player),"Invalid founder");
            game.open(player,"home");
            h.assertTrue(game.menus.get(id).page.cards.getFirst().title().contains("登记国仓"),"Wrong starting goal");
            table.slotsChanged(player.getInventory());
            h.assertTrue(table.getSlot(0).getItem().isEmpty(),"Crafted a second monument");
            player.setItemInHand(hand,ItemStack.EMPTY);
            player.setShiftKeyDown(true);
            level.setBlock(chest,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);
            var vault=(Container)level.getBlockEntity(chest);
            vault.setItem(0,new ItemStack(Items.BREAD,16));
            var useBlock=UseBlockCallback.EVENT.invoker();
            h.assertTrue(useBlock.interact(player,level,hand,hit(chest)).consumesAction() &&
                    Content.pos(chest).equals(r.warehouse),"Chest registration failed");
            for (var block : List.of(Blocks.STRAW_BED,Blocks.BED.pick(DyeColor.RED))) {
                var foot=block.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
                level.setBlock(bed,foot,Block.UPDATE_KNOWN_SHAPE);
                block.setPlacedBy(level,bed,foot,player,block.asItem().getDefaultInstance());
                h.assertTrue(useBlock.interact(player,level,hand,hit(bed)).consumesAction() &&
                        r.beds.contains(Content.pos(bed.south())),"Bed registration failed");
                if (block==Blocks.STRAW_BED) {
                    useBlock.interact(player,level,hand,hit(bed.south()));
                    h.assertTrue(r.beds.isEmpty(),"Registering opposite halves created a second bed");
                    level.removeBlock(bed,false);
                }
            }
            player.setShiftKeyDown(false);
            player.setItemInHand(hand,new ItemStack(Items.COMPASS));
            useBlock.interact(player,level,hand,hit(stone));
            h.assertTrue(player.getMainHandItem().has(DataComponents.LODESTONE_TRACKER),"Compass not bound");
            game.open(player,"people");
            var menu=game.menus.get(id);
            var view=menu.page;
            var recruit=view.cards.getFirst().buttons().getFirst();
            var click=new Network.Choose(view.revision,recruit.action(),"");
            menu.handle(new Network.Choose(view.revision,-6,""));
            menu.handle(click);
            menu.handle(click);
            h.assertTrue(r.people.size()==1 && vault.getItem(0).getCount()==8,"Refresh race lost or duplicated a click");
            h.assertTrue(menu.page.replyTo==view.revision && menu.page.revision!=view.revision,"Stale action token");
            game.open(player,"start");
            var todo=game.menus.get(id);
            var tasks=todo.page;
            h.assertTrue(tasks.strap.startsWith("2 / 6") && tasks.cards.get(2).badge().equals("下一步"),"Worker did not advance checklist");
            todo.handle(new Network.Choose(tasks.revision,tasks.cards.get(2).buttons().getFirst().action(),""));
            h.assertTrue(todo.page.route.equals("recipe LAB"),"Checklist did not link to the desk");
            vault.clearContent();
        } finally {
            game.season.realms.remove(id);
            game.season.nether.remove(id);
            game.season.index();
            game.menus.remove(id);
            game.world.refresh();
            level.getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @GameTest
    public void oldDoubleChestAndHopperRespectBorder(GameTestHelper h) {
        var level=h.getLevel();
        var game=Landlord.get(level);
        BlockPos root=h.absolutePos(new BlockPos(3,2,3));
        var a=new BlockPos(root.getX()|15,root.getY()+35,root.getZ());
        var b=a.east();
        var nation=new Realm(UUID.randomUUID(),"Test",Content.pos(a),game.season.now);
        var claim=Content.pos(a).chunk();
        var left=Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.NORTH).setValue(ChestBlock.TYPE,ChestType.LEFT);
        var right=left.setValue(ChestBlock.TYPE,ChestType.RIGHT);
        var feeder=Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.EAST);
        try {
            level.setBlock(a,left,Block.UPDATE_KNOWN_SHAPE);
            level.setBlock(b,right,Block.UPDATE_KNOWN_SHAPE);
            ((Container)level.getBlockEntity(a)).setItem(0,new ItemStack(Items.BREAD,21));
            ((Container)level.getBlockEntity(b)).setItem(0,new ItemStack(Items.BREAD,35));
            var chest=(ChestBlock)Blocks.CHEST;
            var stranger=h.makeMockPlayer(GameType.SURVIVAL);
            stranger.setPos(a.getX()+1,a.getY(),a.getZ()+2);
            var open=ChestBlock.getContainer(chest,left,level,a,true);
            h.assertTrue(open.getContainerSize()==54 && open.stillValid(stranger),"Expected a real open double chest");
            game.season.claims.put(claim,nation);
            var halfA=ChestBlock.getContainer(chest,left,level,a,true);
            var halfB=ChestBlock.getContainer(chest,right,level,b,true);
            h.assertTrue(halfA.getContainerSize()==27 && halfB.getContainerSize()==27,"Border did not split access");
            h.assertTrue(!open.stillValid(stranger) && !halfA.stillValid(stranger) && halfB.stillValid(stranger),
                    "Previously open chest kept access or public half was blocked");
            h.assertTrue(halfA.getItem(0).getCount()==21 && halfB.getItem(0).getCount()==35,"Border moved items");
            halfA.clearContent();
            halfB.clearContent();
            level.setBlock(a,feeder,Block.UPDATE_ALL);
            level.setBlock(b,Blocks.BARREL.defaultBlockState(),Block.UPDATE_ALL);
            var hopper=(HopperBlockEntity)level.getBlockEntity(a);
            hopper.setItem(0,new ItemStack(Items.BREAD,5));
            HopperBlockEntity.pushItemsTick(level,a,feeder,hopper);
            var barrel=(Container)level.getBlockEntity(b);
            h.assertTrue(Protection.crosses(level,a,b),"Missing border");
            h.assertTrue(hopper.getItem(0).getCount()==5 && barrel.isEmpty(),"Hopper has "+hopper.getItem(0)+" and barrel "+barrel.getItem(0));
            var cart=AbstractMinecart.createMinecart(level,a.getX()+0.5,a.getY(),a.getZ()+0.5,
                    EntityTypes.HOPPER_MINECART,EntitySpawnReason.EVENT,Items.HOPPER_MINECART.getDefaultInstance(),stranger);
            h.assertTrue(Protection.foreignCargo(level,a,cart),"Untrusted cart received goods");
            game.season.claims.remove(claim);
            HopperBlockEntity.pushItemsTick(level,a,feeder,hopper);
            h.assertTrue(hopper.getItem(0).getCount()==4 && barrel.getItem(0).getCount()==1,"Local hopper should still work");
        } finally {
            game.season.claims.remove(claim);
            for (var pos : List.of(a,b)) {
                if (level.getBlockEntity(pos) instanceof Container c) c.clearContent();
                level.removeBlock(pos,false);
            }
        }
        h.succeed();
    }

    @GameTest
    @SuppressWarnings("removal")
    public void bedsPistonsAndFlowRespectRealBorders(GameTestHelper h) {
        var level=h.getLevel();
        var game=Landlord.get(level);
        var player=h.makeMockServerPlayerInLevel();
        BlockPos root=h.absolutePos(new BlockPos(3,2,3));
        var a=new BlockPos(root.getX()|15,root.getY()+75,root.getZ());
        var b=a.east();
        var claim=Content.pos(b).chunk();
        var nation=new Realm(UUID.randomUUID(),"Test",Content.pos(b),game.season.now);
        var walls=List.of(a.below(),b.below(),a.west(),a.north(),a.south(),b.east(),b.north(),b.south());
        try {
            for (var p : walls) level.setBlock(p,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            game.season.claims.put(claim,nation);
            player.setYRot(-90f);
            var hand=InteractionHand.MAIN_HAND;
            for (var bed : List.of(Blocks.BED.pick(DyeColor.RED),Blocks.STRAW_BED)) {
                player.setItemInHand(hand,new ItemStack(bed.asItem()));
                var result=player.getMainHandItem().useOn(new UseOnContext(player,hand,hit(a.below())));
                h.assertTrue(result==InteractionResult.FAIL && level.isEmptyBlock(a) && level.isEmptyBlock(b),
                        "Bed head crossed a border");
            }
            level.setBlock(a,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            h.assertTrue(!new PistonStructureResolver(level,a.west(),Direction.EAST,true).resolve(),"Piston crossed border");
            game.season.claims.remove(claim);
            h.assertTrue(new PistonStructureResolver(level,a.west(),Direction.EAST,true).resolve(),"Local piston blocked");
            game.season.claims.put(claim,nation);
            level.setBlock(a,Blocks.WATER.defaultBlockState(),Block.UPDATE_ALL);
            Fluids.WATER.tick(level,a,level.getBlockState(a),level.getFluidState(a));
            h.assertTrue(level.getFluidState(b).isEmpty(),"External water entered a claim");
            game.season.claims.remove(claim);
            Fluids.WATER.tick(level,a,level.getBlockState(a),level.getFluidState(a));
            h.assertTrue(!level.getFluidState(b).isEmpty(),"Water did not update after releasing the claim");
            level.removeBlock(a,false);
            level.removeBlock(b,false);
            h.assertTrue(player.getMainHandItem().useOn(new UseOnContext(player,hand,hit(a.below()))).consumesAction()
                    && level.getBlockState(b).getBlock()==Blocks.STRAW_BED,"Local bed could not be placed");
        } finally {
            game.season.claims.remove(claim);
            level.removeBlock(a,false);
            level.removeBlock(b,false);
            for (var p : walls) level.removeBlock(p,false);
            level.getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @GameTest
    public void scoutsRoundWallsAndSpidersCanClimbThem(GameTestHelper h) {
        var level=h.getLevel();
        var world=Landlord.get(level).world;
        Pos at=Content.pos(h.absolutePos(new BlockPos(3,2,3))).add(0,85,0);
        var center=CombatPort.Point.at(at);
        var start=CombatPort.Point.at(at.add(-4,0,0));
        var goal=CombatPort.Point.at(at.add(4,0,0));
        try {
            for (int x=-7;x<=7;x++) for (int z=-5;z<=5;z++) world.setBlock(at.add(x,-1,z),"stone",0);
            for (int dy=0;dy<=2;dy++) for (int z=-1;z<=1;z++) world.setBlock(at.add(0,dy,z),"stone",0);
            var scout=start;
            boolean detour=false;
            for (int i=0;i<12 && scout.flat2(goal)>0.45;i++) {
                var next=world.walk(scout,goal,1,center);
                h.assertTrue(next.y()==start.y() && next.flat2(scout)<=4.01,"Passed through obstacle or exceeded speed");
                if (Math.abs(next.z()-center.z())>1.5) detour=true;
                scout=next;
            }
            h.assertTrue(detour && scout.flat2(goal)<=0.45,"Could not route around a three-wide wall: "+scout);
            var spider=world.walk(CombatPort.Point.at(at.add(-2,0,0)),center,3,center);
            h.assertTrue(spider.y()==at.y()+3 && spider.flat2(center)<0.01,"Spider failed to climb");
            for (int x=-4;x<=-2;x++) world.setBlock(at.add(x,2,0),"stone",0);
            var under=world.walk(start,CombatPort.Point.at(at.add(-2,0,0)),3,center);
            h.assertTrue(under.y()==at.y(),"Spider jumped through ceiling");
        } finally {
            for (int x=-7;x<=7;x++) for (int z=-5;z<=5;z++) world.setBlock(at.add(x,-1,z),"air",0);
            for (int dy=0;dy<=2;dy++) for (int z=-1;z<=1;z++) world.setBlock(at.add(0,dy,z),"air",0);
            for (int x=-4;x<=-2;x++) world.setBlock(at.add(x,2,0),"air",0);
        }
        h.succeed();
    }

    @GameTest
    @SuppressWarnings("removal")
    public void twoLordsPlayAMineContest(GameTestHelper h) {
        var level=h.getLevel();
        var first=h.makeMockServerPlayerInLevel();
        var second=h.makeMockServerPlayerInLevel();
        var game=Landlord.game(first);
        var s=game.season;
        var w=game.world;
        var original=s.mine(1);
        var center=Content.pos(h.absolutePos(new BlockPos(3,3,3))).add(0,0,144);
        var site=new Mine(1,"测试矿",Tech.C02,center);
        var boxes=new ArrayList<BlockPos>();
        long before=s.now;
        try {
            h.assertTrue(w.player(first.getUUID())==first && w.player(second.getUUID())==second,"Missing mock player");
            s.mines.put(1,site);
            w.placePost(site);
            h.assertTrue(site.placed,"No post");
            var sameSpot=site.post;
            site.placed=false;
            w.placePost(site);
            h.assertTrue(sameSpot.equals(site.post),"Duplicated an existing public marker");
            for (var player : List.of(first,second)) {
                var pos=w.surface(center.add(player==first?-108:108,0,0));
                var r=new Realm(player.getUUID(),player==first?"甲":"乙",pos,s.now);
                s.realms.put(r.owner,r);
                r.online=true;
                r.learned.add(Tech.T03);
                r.machines.put(1,new Machine(1,Kind.CAMP,pos.add(1,0,0),0));
                r.warehouse=pos.add(0,0,1);
                boxes.add(Content.block(r.warehouse));
                level.setBlock(boxes.getLast(),Blocks.BARREL.defaultBlockState(),Block.UPDATE_ALL);
                w.stock(r.warehouse).add(Goods.SUPPLY,5);
                w.stock(r.warehouse).add(Goods.PARTS,5);
                player.getInventory().setItem(2,new ItemStack(Items.LAPIS_LAZULI,player==first?19:38));
                player.addEffect(new MobEffectInstance(MobEffects.SPEED,1300,1));
                player.setHealth(12);
                player.teleportTo(pos.x()+0.5,pos.y(),pos.z()+0.5);
            }
            s.index();
            var a=s.realm(first.getUUID());
            var b=s.realm(second.getUUID());
            var war=War.mine(s,w,a,1);
            War.mine(s,w,b,1);
            a.troops.add(Unit.ZOMBIE);
            a.squad.add(Unit.ZOMBIE);
            war.deploy(s,w,a);
            war.deposit(s,w,a,Goods.SUPPLY);
            war.deposit(s,w,b,Goods.PARTS);
            game.advance(900);
            h.assertTrue(war.active && s.battleSaves.size()==2 && first.getInventory().isEmpty() &&
                    second.getInventory().isEmpty() && !first.hasEffect(MobEffects.SPEED),"Transit failure");
            var unit=war.a.units.getFirst();
            boolean rejected=false;
            try { game.order(first,war.id+1,War.Command.RETREAT); }
            catch (Rule invalid) { rejected=true; }
            h.assertTrue(rejected && unit.live(),"Wrong battle id could withdraw troops");
            game.order(first,war.id,War.Command.GUARD);
            h.assertTrue(war.a.command==War.Command.GUARD && war.a.anchor!=null,"Guard did not reach the battle");
            var mob=level.getEntity(unit.id);
            h.assertTrue(mob!=null && Protection.actor(mob) && !mob.shouldBeSaved(),"Unit not ephemeral");
            h.assertTrue(!first.addEffect(new MobEffectInstance(MobEffects.SPEED,100,3)),"External potion was accepted");
            var point=CombatPort.Point.at(site.post.add(0,0,2));
            w.moveLord(a.owner,point);
            w.moveLord(b.owner,CombatPort.Point.at(site.post.add(2,0,2)));
            game.advance(1);
            first.attack(second);
            first.attack(second);
            h.assertTrue(war.b.hp==27 && war.a.held==0 && war.b.held==0,"Hit limit or contested point failed");
            game.engine.presence(b.owner,false);
            game.advance(5);
            h.assertTrue(war.elapsed==1 && war.frozen(),"Disconnected side did not freeze contest");
            first.tickCount+=2;
            rejected=false;
            try { game.order(first,war.id,War.Command.RETREAT); }
            catch (Rule frozen) { rejected=true; }
            h.assertTrue(rejected && unit.live(),"Commands were accepted during a freeze");
            game.engine.presence(b.owner,true);
            game.order(first,war.id,War.Command.RALLY);
            h.assertTrue(war.a.command==War.Command.RALLY,"Could not rally after reconnect");
            w.moveLord(b.owner,war.b.base);
            game.advance(3);
            h.assertTrue(war.a.held==3 && !war.frozen(),"Control after reconnect failed");
            war.surrender(s,w,b.owner);
            h.assertTrue(s.wars.isEmpty() && s.battleSaves.isEmpty() && a.owner.equals(site.holder)
                    && a.borrowed==Tech.C02 && a.merit.conquest()==0,"Early surrender or journal failure");
            h.assertTrue(mob.isRemoved() && first.getInventory().getItem(2).getCount()==19 &&
                    second.getInventory().getItem(2).getCount()==38,"Lost inventory or leaked actor");
            h.assertTrue(first.hasEffect(MobEffects.SPEED) && first.getHealth()==12
                    && w.lord(a.owner).distance(CombatPort.Point.at(a.monument))<0.1,"Didn't restore home character");
        } finally {
            var battle=s.war(first.getUUID());
            if (battle!=null) battle.interrupt(s,w);
            for (var player : List.of(first,second)) {
                game.menus.remove(player.getUUID());
                s.realms.remove(player.getUUID());
                level.getServer().getPlayerList().remove(player);
            }
            if (site.placed) level.removeBlock(Content.block(site.post),false);
            for (var box : boxes) {
                if (level.getBlockEntity(box) instanceof Container c) c.clearContent();
                level.removeBlock(box,false);
            }
            s.mines.put(1,original);
            s.now=before;
            s.index();
            w.refresh();
            game.save();
        }
        h.succeed();
    }

    @GameTest
    @SuppressWarnings("removal")
    public void combatPlayerSnapshot(GameTestHelper h) {
        var player=h.makeMockServerPlayerInLevel();
        try {
            var inventory=player.getInventory();
            var stack=new ItemStack(Items.EMERALD,37);
            stack.set(DataComponents.CUSTOM_NAME,Component.literal("松涛郡的凭证"));
            inventory.setItem(5,stack);
            inventory.setSelectedSlot(5);
            player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.GOLDEN_HELMET));
            player.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.CLOCK));
            player.addEffect(new MobEffectInstance(MobEffects.SPEED,1234,1));
            player.setHealth(14);
            player.getFoodData().setFoodLevel(7);
            player.experienceLevel=9;
            var save=BattleSave.capture(player);
            BattleSave.prepare(player);
            h.assertTrue(inventory.isEmpty() && player.getActiveEffects().isEmpty(),"Personal inventory entered combat");
            h.assertTrue(player.getHealth()==30 && player.getAttributeBaseValue(Attributes.MAX_HEALTH)==30,"Wrong combat health");
            BattleSave.restore(player,save);
            h.assertTrue(inventory.getSelectedSlot()==5 && ItemStack.matches(inventory.getItem(5),stack),"Lost custom components");
            h.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.GOLDEN_HELMET) &&
                    player.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.CLOCK),"Lost equipment");
            h.assertTrue(player.hasEffect(MobEffects.SPEED) && player.getHealth()==14 &&
                    player.getFoodData().getFoodLevel()==7 && player.experienceLevel==9,"Lost character state");
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @GameTest
    public void foundingRecipe(GameTestHelper h) {
        List<Item> pattern=List.of(Items.GLASS,Items.DIAMOND,Items.GLASS,Items.GOLD_INGOT,Items.LODESTONE,
                Items.GOLD_INGOT,Items.IRON_BLOCK,Items.BLAZE_POWDER,Items.IRON_BLOCK);
        CraftingInput input=CraftingInput.of(3,3,pattern.stream().map(ItemStack::new).toList());
        var recipe=h.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,h.getLevel());
        h.assertTrue(recipe.isPresent(),"Founding recipe did not load");
        h.assertTrue(recipe.get().value().assemble(input).getItem()==Content.ITEMS.get(Kind.MONUMENT),"Wrong monument");
        h.assertTrue(CrafterBlock.getPotentialResults(h.getLevel(),input).isEmpty(),"Auto crafter bypassed personal travel");
        h.succeed();
    }

    @GameTest
    public void ledgerAndAtlasPackets(GameTestHelper h) {
        var wire=new PayloadCheck(h.getLevel().registryAccess());
        var home=new Pos(-29_998_000,90,29_998_000);
        var season=new Season(1783011360,home);
        for (Cue cue : Cue.values()) wire.roundTrip(new Network.Sound(cue));
        for (var command : War.Command.values()) wire.roundTrip(new Network.Tactic(12345,command.ordinal()));
        wire.roundTrip(new Network.Choose(Long.MAX_VALUE,-4,"青穗庄 · 启用工坊"));
        wire.roundTrip(new Network.Choose(90,34,"构件".repeat(80)));
        var survey=new Survey(-48,22,0x1ffffff,"请先亲自踏入下界");
        wire.roundTrip(new Network.Outline(Archive.JSON.toJson(survey)));
        wire.roundTrip(new Network.Outline("null"));
        wire.roundTrip(new Network.Contest("null"));
        Realm local=null;
        for (int i=0;i<16;i++) {
            var r=new Realm(UUID.randomUUID(),"ValleyPlayer"+i,home.add(128*i,0,0),season.now);
            r.name="河谷领地".repeat(4);
            for (int n=0;n<8;n++) {
                var marker=r.monument.add(16*(n+3),0,80);
                r.land.put(marker.chunk(),marker);
            }
            season.realms.put(r.owner,r);
            local=r;
        }
        for (int i=0;i<1600;i++) {
            var m=new Machine(i+1,i<300?Kind.PACKER:Kind.SHAFT,local.monument.add(i%16,1+i/256,(i/16)%16),1);
            m.status="缺少操作员 · 请指派居民或亲自代班";
            local.machines.put(m.id,m);
        }
        season.index();
        var atlas=wire.map(AtlasData.forPlayer(season,local.owner));
        h.assertTrue(atlas.workshops().size()==256 && atlas.links().size()==1280,"Unexpected overlays");
        var visitor=wire.map(AtlasData.forPlayer(season,UUID.randomUUID()));
        h.assertTrue(visitor.workshops().isEmpty() && visitor.links().isEmpty(),"Visitor received workshops");
        System.out.println("Large atlas round trips: "+wire);
        h.succeed();
    }

    @GameTest
    public void facilities(GameTestHelper h) throws Exception {
        var expected=System.getProperty("landlord.packed");
        if (expected!=null) {
            var source=java.nio.file.Path.of(Landlord.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            h.assertTrue(java.nio.file.Files.isSameFile(source,java.nio.file.Path.of(expected)),
                    "The server loaded loose classes instead of the release: "+source);
            System.out.println("Verified packaged mod: "+source);
        }
        int i=0;
        for (Kind kind : Kind.values()) {
            Block block=Content.BLOCKS.get(kind);
            h.setBlock(1+i%5,2,1+i/5,block);
            h.assertBlockPresent(block,1+i%5,2,1+i/5);
            h.assertTrue(block.asItem()==Content.ITEMS.get(kind),"Bad block item: "+kind);
            var pos=h.absolutePos(new BlockPos(1+i%5,2,1+i/5));
            h.assertTrue(h.getLevel().getBlockState(pos).is(net.minecraft.tags.BlockTags.BLOCKS_MOTION_IN_HEIGHTMAP_NO_LEAVES)
                    && h.getLevel().getBlockState(pos).is(net.minecraft.tags.BlockTags.WITHER_IMMUNE),
                    "Incomplete block tags: "+kind);
            var items=Block.getDrops(h.getLevel().getBlockState(pos),h.getLevel(),pos,null);
            h.assertTrue(kind==Kind.MONUMENT ? items.isEmpty() :
                    items.size()==1 && items.getFirst().is(block.asItem()) && items.getFirst().getCount()==1,
                    "Unexpected dismantling result for "+kind+" "+items);
            i++;
        }
        h.succeed();
    }

    @GameTest
    public void allValleyTreeTypesHaveRealLeaves(GameTestHelper h) {
        var level=h.getLevel();
        Pos at=Content.pos(h.absolutePos(new BlockPos(4,2,7)));
        Season s=new Season(Instant.now().getEpochSecond(),at.add(1000,0,0));
        var w=new MinecraftWorld(level,s,()->{});
        UUID owner=UUID.randomUUID();
        s.nether.add(owner);
        var r=Land.found(s,w,owner,"Test",at.add(0,0,1));
        r.learned.add(Tech.B01);
        r.online=true;
        var yard=Land.place(s,w,r,Kind.FORESTER,at,0);
        var seeds=new ArrayList<>(Goods.TREE_SEEDS);
        seeds.sort(String::compareTo);
        var area=yard.area();
        for (int i=0;i<seeds.size();i++) {
            Pos p=area.get(i*2);
            w.setBlock(p.add(0,-1,0),"dirt",0);
            w.setBlock(p,seeds.get(i),0);
        }
        new Engine(s,w).advance(30*Time.MINUTE);
        for (int i=0;i<seeds.size();i++) {
            Pos p=area.get(i*2);
            h.assertTrue(w.block(p).endsWith("_log") && w.block(p.add(0,3,0)).equals(w.block(p)) &&
                    w.block(p.add(0,4,0)).endsWith("_leaves"),"Tree failed: "+seeds.get(i));
        }
        h.succeed();
    }

    @GameTest
    public void tenHourProductionInRealContainers(GameTestHelper h) {
        var level=h.getLevel();
        var base=Content.pos(h.absolutePos(new BlockPos(4,2,4))).add(0,56,0);
        var s=new Season(Instant.now().getEpochSecond(),base.add(1600,0,1600));
        var world=new MinecraftWorld(level,s,()->{});
        var owner=UUID.randomUUID();
        s.nether.add(owner);
        var r=Land.found(s,world,owner,"河谷",base.add(5,0,0));
        r.online=true;
        r.learned.add(Tech.T01);
        r.enqueue(Tech.T02,false);
        r.enqueue(Tech.T03,false);
        var touched=new LinkedHashSet<BlockPos>();
        class Site {
            void put(Pos p,BlockState state) {
                var pos=Content.block(p);
                if (touched.add(pos)) h.assertTrue(level.isEmptyBlock(pos),"Fixture must start in air");
                level.setBlock(pos,state,Block.UPDATE_KNOWN_SHAPE);
            }
            Machine machine(Kind kind,int x,int z,int face) {
                Pos pos=base.add(x,0,z);
                BlockState state=Content.BLOCKS.get(kind).defaultBlockState();
                if (!kind.wire()) state=state.setValue(Content.Facility.FACING,face==0 ? Direction.NORTH : Direction.SOUTH);
                put(pos,state);
                Machine m=Land.place(s,world,r,kind,pos,face);
                if (kind.staffed) {
                    int n=r.people.size();
                    var bed=base.add(4+n,0,4);
                    var pillow=Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING,Direction.NORTH)
                            .setValue(AbstractBedBlock.PART,BedPart.HEAD);
                    put(bed,pillow);
                    put(bed.add(0,0,1),pillow.setValue(AbstractBedBlock.PART,BedPart.FOOT));
                    r.beds.add(bed);
                    var resident=new Resident(List.of("阿禾","小满","青石","白露").get(n),"测试",Role.GATHER,s.now);
                    r.people.add(resident);
                    r.assign(resident.id,m.id);
                }
                return m;
            }
        }
        var site=new Site();
        try {
            var farm=site.machine(Kind.FARM,0,0,0);
            site.machine(Kind.HARVESTER,0,-1,0);
            site.machine(Kind.SEEDER,1,0,0);
            for (Pos p : farm.area()) {
                site.put(p.add(0,-1,0),Blocks.FARMLAND.defaultBlockState());
                site.put(p,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
            }
            site.put(farm.back(),Blocks.BARREL.defaultBlockState());
            var oven=site.machine(Kind.OVEN,0,2,2);
            var table=site.machine(Kind.PACKER,0,4,2);
            table.pack=Goods.PARTS;
            site.machine(Kind.LAB,-2,4,0);
            for (int z : new int[]{-1,9}) {
                var wheel=site.machine(Kind.WATERWHEEL,-1,z,0);
                for (int d=1;d<=3;d++) site.put(wheel.pos.add(0,-d,0),Fluids.WATER.getFlowing(8,true).createLegacyBlock());
                h.assertTrue(world.waterDrop(wheel.pos)==2,"Falling water must count as a two-block drop");
            }
            for (int z=0;z<9;z++) site.machine(Kind.SHAFT,-1,z,0);
            var chest=Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.NORTH);
            site.put(oven.front(),chest.setValue(ChestBlock.TYPE,ChestType.LEFT));
            r.warehouse=oven.front().add(1,0,0);
            site.put(r.warehouse,chest.setValue(ChestBlock.TYPE,ChestType.RIGHT));
            site.put(table.front(),Blocks.CHEST.defaultBlockState());
            world.stock(farm.back()).add(Goods.WHEAT,3);
            var vault=r.vault(world);
            h.assertTrue(vault==world.stock(table.back()),"The two halves must share one bread reserve");
            vault.add(Goods.BREAD,16);
            vault.add("oak_planks",32);
            vault.add(Goods.IRON,8);
            r.breadFloor=16;
            var engine=new Engine(s,world);
            for (int i=0;i<120;i++) {
                for (var employee : r.people) Arrays.fill(employee.experience,0);
                if (i==12) table.pack=Goods.SUPPLY;
                engine.advance(5L*Time.MINUTE);
            }
            world.refresh();
            h.assertTrue(r.beds.size()==4 && r.people.size()==4,"All four beds must survive registration");
            h.assertTrue(farm.batches==120 && oven.batches==120,"Batches "+farm.batches+"/"+oven.batches+" "+farm.status+" "+oven.status);
            h.assertTrue(world.stock(oven.back()).count(Goods.WHEAT)==3,"Wheat should balance");
            h.assertTrue(r.vault(world).count(Goods.BREAD)==68,"Bread: "+r.vault(world).count(Goods.BREAD));
            var out=world.stock(table.front());
            h.assertTrue(out.count(Goods.SUPPLY)==6 && out.count(Goods.PARTS)==2,"Packing output: "+table.status);
            h.assertTrue(r.knows(Tech.T02) && r.science.getOrDefault(Tech.T03,0L)==4L*Time.HOUR_WORK,"Research mismatch");
        } finally {
            for (var p : touched) {
                if (level.getBlockEntity(p) instanceof Container c) c.clearContent();
                level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        h.succeed();
    }

    @GameTest
    public void physicalProduction(GameTestHelper h) {
        BlockPos oven=h.absolutePos(new BlockPos(3,2,3));
        Pos at=Content.pos(oven);
        Season season=new Season(Instant.now().getEpochSecond(),at.add(1500,0,1500));
        UUID owner=UUID.randomUUID();
        season.nether.add(owner);
        MinecraftWorld world=new MinecraftWorld(h.getLevel(),season,()->{});
        Realm realm=Land.found(season,world,owner,"Test",at.add(3,0,0));
        realm.online=true;
        realm.learned.add(Tech.T01);
        h.setBlock(3,2,3,Content.BLOCKS.get(Kind.OVEN));
        h.setBlock(3,2,4,Blocks.CHEST);
        h.setBlock(3,2,2,Blocks.CHEST);
        h.setBlock(4,2,3,Content.BLOCKS.get(Kind.STEAM));
        h.setBlock(4,2,4,Blocks.BARREL);
        h.setBlock(4,1,3,Blocks.WATER);
        Machine bakery=Land.place(season,world,realm,Kind.OVEN,at,0);
        realm.learned.add(Tech.T06);
        Machine steam=Land.place(season,world,realm,Kind.STEAM,at.add(1,0,0),0);
        Resident baker=new Resident("小满","测试",Role.CRAFT,season.now);
        realm.people.add(baker);
        realm.assign(baker.id,bakery.id);
        Container source=(Container)h.getLevel().getBlockEntity(oven.south());
        ItemStack named=new ItemStack(Items.WHEAT,6);
        named.set(DataComponents.CUSTOM_NAME,Component.literal("Do not spend"));
        source.setItem(0,named);
        source.setItem(1,new ItemStack(Items.WHEAT,3));
        world.stock(steam.back()).add("coal",1);
        Engine engine=new Engine(season,world);
        engine.advance(600);
        world.refresh();
        h.assertTrue(world.stock(bakery.front()).count("bread")==1,"No bread in real chest: "+bakery.status);
        h.assertTrue(source.getItem(0).getCount()==6 && source.getItem(1).isEmpty(),"Modified wrong slots");
        h.assertTrue(world.stock(steam.back()).count("coal")==0,"Fuel was not consumed");
        h.assertTrue(steam.fuel==25L*Time.MINUTE_WORK,"Idle fuel was consumed");
        h.succeed();
    }
}
