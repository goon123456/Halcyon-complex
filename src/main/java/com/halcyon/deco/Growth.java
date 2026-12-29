package com.halcyon.deco;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;

/** Blood, scratches, flesh or Lacquer lying on the faces around it. It never spreads by itself. */
public class Growth extends MultifaceBlock {
    private final MultifaceSpreader spreader = new MultifaceSpreader(this);

    public Growth(Properties properties) {
        super(properties);
    }

    @Override
    public MultifaceSpreader getSpreader() {
        return spreader;
    }

    @Override
    protected MapCodec<? extends MultifaceBlock> codec() {
        return MapCodec.unit(this);
    }
}
