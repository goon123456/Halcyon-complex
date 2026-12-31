package com.halcyon.graft;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A piece of a boss. It is still alive, more or less. It goes into somebody on a table, see entity/Surgery.java. */
public class GraftItem extends Item {
    public final Graft kind;

    public GraftItem(Graft kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    /** There is only the one, so it waits. */
    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;
    }
}
