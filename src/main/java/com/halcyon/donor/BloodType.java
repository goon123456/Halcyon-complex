package com.halcyon.donor;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/**
 * The eight kinds of blood there are, as numbers from 0 to 7: 1 for an A in it, 2 for a B, 4 for the plus. Which one somebody has
 * depends only on who they are and on the world, so it is the same for as long as they play there.
 */
public final class BloodType {
    public static final String[] NAMES = {"O\u2212", "A\u2212", "B\u2212", "AB\u2212", "O+", "A+", "B+", "AB+"};
    /** Out of twenty people, more even than it really is so that the rare ones turn up among friends. */
    private static final int[] SPREAD = {0, 1, 1, 1, 2, 2, 3, 4, 4, 4, 4, 5, 5, 5, 5, 6, 6, 6, 7, 7};
    /** What a machine may ask for: nothing that hardly anybody or everybody can give. */
    public static final int[] ASKED = {1, 2, 3, 5, 6};
    private static final String SET = "halcyon_blood";

    private BloodType() {}

    /** Whether blood of one kind may go into another: as with people, it must bring nothing that is not there already. */
    public static boolean suits(int blood, int into) {
        return (blood & ~into) == 0;
    }

    public static int of(Player player) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.contains(SET)) return kept.getInt(SET) & 7;
        UUID id = player.getUUID();
        long mix = id.getMostSignificantBits() * 31 ^ id.getLeastSignificantBits() ^ (player.level() instanceof ServerLevel level ? level.getServer().overworld().getSeed() : 0) * 0x9E3779B97F4A7C15L;
        mix = (mix ^ mix >>> 31) * 0xBF58476D1CE4E5B9L;
        return SPREAD[(int) Math.floorMod(mix ^ mix >>> 29, (long) SPREAD.length)];
    }

    /** For commands. */
    public static void set(Player player, int type) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt(SET, type & 7);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }
}
