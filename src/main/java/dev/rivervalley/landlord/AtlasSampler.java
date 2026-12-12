package dev.rivervalley.landlord;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Reads only the supplied chunk. Used on the client and by the isolated map verifier. */
public final class AtlasSampler {
    private AtlasSampler() {}

    public static byte[] sample(Level level,LevelChunk chunk) {
        int bx=chunk.getPos().getMinBlockX(),bz=chunk.getPos().getMinBlockZ();
        byte[] cells=new byte[256];
        int[] north=new int[16];
        BlockPos.MutableBlockPos p=new BlockPos.MutableBlockPos();
        for (int z=0;z<16;z++) {
            int previous=0;
            for (int x=0;x<16;x++) {
                int height=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
                int y=height;
                MapColor color=MapColor.NONE;
                while (y>=level.getMinY() && y>height-12 && color==MapColor.NONE) {
                    p.set(bx+x,y,bz+z);
                    var state=chunk.getBlockState(p);
                    color=state.getFluidState().is(FluidTags.WATER)?MapColor.WATER:state.getMapColor(level,p);
                    if (color==MapColor.NONE) --y;
                }
                int slope=(z==0?0:y-north[x])+(x==0?0:y-previous);
                int shade=slope>0?2:slope<0?slope<-3?3:0:1;
                if (color==MapColor.WATER) {
                    int depth=0;
                    while (depth<9 && chunk.getBlockState(p.set(bx+x,y-depth,bz+z)).getFluidState().is(FluidTags.WATER)) ++depth;
                    shade=depth<2?2:depth<4?1:depth<7?0:3;
                }
                cells[z*16+x]=(byte)(color==MapColor.NONE?0:(color.id<<2)|shade);
                north[x]=previous=y;
            }
        }
        return cells;
    }
}
