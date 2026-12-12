package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.Kind;
import dev.rivervalley.landlord.core.Cue;
import net.minecraft.sounds.SoundEvent;
import dev.rivervalley.landlord.core.Pos;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;
import java.util.*;

public final class Content {
    private Content() {}
    public static final Map<Kind,Block> BLOCKS = new EnumMap<>(Kind.class);
    public static final Map<Kind,Item> ITEMS = new EnumMap<>(Kind.class);
    public static final Map<Cue,SoundEvent> SOUNDS=new EnumMap<>(Cue.class);
    private static final Map<Block,Kind> KINDS = new IdentityHashMap<>();
    public static Item supply, parts;

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("landlord",path); }
    public static BlockPos block(Pos p) { return new BlockPos(p.x(),p.y(),p.z()); }
    public static Pos pos(BlockPos p) { return new Pos(p.getX(),p.getY(),p.getZ()); }
    public static Kind kind(BlockState state) { return KINDS.get(state.getBlock()); }
    public static int facing(Direction dir) {
        return switch (dir) { case EAST -> 1; case SOUTH -> 2; case WEST -> 3; default -> 0; };
    }

    private static Item crate(String path) {
        var key = ResourceKey.create(Registries.ITEM,id(path));
        return Registry.register(BuiltInRegistries.ITEM,key,new Item(new Item.Properties().setId(key)));
    }

    static void register() {
        for (Cue cue : Cue.values()) {
            Identifier key=id(cue.path());
            SOUNDS.put(cue,Registry.register(BuiltInRegistries.SOUND_EVENT,key,SoundEvent.createVariableRangeEvent(key)));
        }
        for (Kind kind : Kind.values()) {
            var blockKey=ResourceKey.create(Registries.BLOCK,id(kind.path()));
            var itemKey=ResourceKey.create(Registries.ITEM,id(kind.path()));
            var props=BlockBehaviour.Properties.of().setId(blockKey).mapColor(MapColor.COLOR_BROWN)
                    .strength(kind==Kind.MONUMENT ? -1.0F : kind.wire() ? 0.65F : 1.8F,3600000.0F)
                    .sound(kind==Kind.MONUMENT ? SoundType.DEEPSLATE : kind.wire() ? SoundType.COPPER : SoundType.WOOD)
                    .pushReaction(PushReaction.IMMOVEABLE).noOcclusion();
            if (kind==Kind.MONUMENT) props.lightLevel(state->8);
            Block block=kind.wire() ? new Line(kind,props) : new Facility(kind,props);
            Registry.register(BuiltInRegistries.BLOCK,blockKey,block);
            BLOCKS.put(kind,block);
            KINDS.put(block,kind);
            Item item=new DeviceItem(block,new Item.Properties().setId(itemKey).useBlockDescriptionPrefix(),kind);
            Registry.register(BuiltInRegistries.ITEM,itemKey,item);
            ITEMS.put(kind,item);
        }
        supply=crate("supply_crate");
        parts=crate("parts_crate");
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(out -> {
            for (Kind kind : Kind.values()) out.accept(ITEMS.get(kind));
            out.accept(supply);
            out.accept(parts);
        });
    }

    static final class Facility extends Block {
        static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private final Kind kind;
        Facility(Kind kind, Properties properties) {
            super(properties);
            this.kind=kind;
            registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            builder.add(FACING);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
        }
        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            if (kind==Kind.MARKER) return Block.column(8,0,16);
            if (kind==Kind.MONUMENT) return Block.column(14,0,16);
            if (kind==Kind.FARM || kind==Kind.LAB) return Block.column(16,0,14);
            if (kind==Kind.HARVESTER) return Block.column(16,0,10);
            return Shapes.block();
        }
    }

    static final class Line extends PipeBlock {
        private final Kind kind;
        Line(Kind kind, Properties properties) {
            super(kind==Kind.CABLE ? 4.0F : 6.0F,properties);
            this.kind=kind;
            BlockState state=stateDefinition.any();
            for (var property : PROPERTY_BY_DIRECTION.values()) state=state.setValue(property,false);
            registerDefaultState(state);
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            for (var property : PROPERTY_BY_DIRECTION.values()) builder.add(property);
        }
        private boolean connects(BlockState adjacent) {
            return kind.connects(Content.kind(adjacent));
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            BlockState state=defaultBlockState();
            for (Direction d : Direction.values())
                state=state.setValue(PROPERTY_BY_DIRECTION.get(d),connects(ctx.getLevel().getBlockState(ctx.getClickedPos().relative(d))));
            return state;
        }
        @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
                BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState adjacent, RandomSource random) {
            return state.setValue(PROPERTY_BY_DIRECTION.get(direction),connects(adjacent));
        }
    }
}
