package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** How far round the blades of a fan are. Only the players' own games know, and nobody has to agree. */
public class FanEntity extends BlockEntity {
    private float speed, turned, before;
    private int hum;

    public FanEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.FAN.get(), pos, state);
        speed = state.getValue(Fan.POWERED) ? 0 : 17;
        turned = before = pos.hashCode() % 360;
    }

    void tick() {
        speed += ((getBlockState().getValue(Fan.POWERED) ? 0 : 17) - speed) * 0.03f;
        if (speed < 0.05f) speed = 0;
        before = turned;
        turned += speed;
        if (turned >= 360) { turned -= 360; before -= 360; }
        if (speed > 6 && --hum <= 0) { // the sound fades in and out, so one lies over the next
            level.playLocalSound(worldPosition, ModSounds.FAN.get(), SoundSource.BLOCKS, 0.4f, speed / 17, false);
            hum = 40;
        }
    }

    public float degrees(float partial) {
        return Mth.lerp(partial, before, turned);
    }
}
