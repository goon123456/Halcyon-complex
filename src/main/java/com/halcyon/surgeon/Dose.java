package com.halcyon.surgeon;

import com.halcyon.Halcyon;
import com.halcyon.entity.Fallen;
import com.halcyon.hunt.Burrow;
import com.halcyon.hunt.Clutch;
import com.halcyon.hunt.Down;
import com.halcyon.infection.Fits;
import com.halcyon.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** What is in the mad surgeon's syringes. */
public enum Dose {
    /** A Weaver's eggs. In five minutes they hatch, unless somebody cuts them out. */
    EGGS("egg_injector"),
    /** It gnaws about in there, and then it wants out. */
    RAT("rat_injector"),
    /** All of their dinner, and sometimes more than that. */
    EMETIC("emetic"),
    /** They go down and sleep, and can be dragged, carried and strapped to a table. */
    SEDATIVE("sedative"),
    /** Half as big, for a while. */
    SHRINK("shrinking_serum"),
    /** Their hands do things by themselves. */
    NERVES("nerve_agent");

    private static final ResourceLocation SMALL = Halcyon.id("shrunk");
    private static final String SMALL_LEFT = "HalcyonSmall", NERVES_LEFT = "HalcyonNerves";
    private static final int SLEEPS = 20 * 25, SMALL_FOR = 20 * 180, NERVES_FOR = 20 * 60;

    public final String id;

    Dose(String id) {
        this.id = id;
    }

    public void into(ServerPlayer on) {
        CompoundTag kept = on.getPersistentData();
        switch (this) {
            case EGGS -> {
                if (!Clutch.has(on)) Clutch.set(on, Clutch.LENGTH);
                on.level().playSound(null, on.getX(), on.getY() + 1, on.getZ(), ModSounds.EGGS_SQUIRM.get(), SoundSource.PLAYERS, 1.2f, 0.9f);
                Tools.groan(on, 1.6f);
            }
            case RAT -> {
                if (!Burrow.has(on)) Burrow.begin(on);
                on.level().playSound(null, on.getX(), on.getY() + 1, on.getZ(), ModSounds.RAT_ENTER.get(), SoundSource.PLAYERS, 1, 1);
                Tools.groan(on, 1.6f);
            }
            case EMETIC -> {
                if (!on.isPassenger() && !Down.is(on)) Fits.begin(on, on.getRandom().nextInt(3) == 0 ? Fits.Fit.VOMIT_BLOOD : Fits.Fit.VOMIT);
            }
            case SEDATIVE -> Fallen.sedate(on, SLEEPS);
            case SHRINK -> kept.putInt(SMALL_LEFT, SMALL_FOR);
            case NERVES -> kept.putInt(NERVES_LEFT, NERVES_FOR);
        }
    }

    static void wearOff(ServerPlayer on) {
        on.getPersistentData().remove(SMALL_LEFT);
        on.getPersistentData().remove(NERVES_LEFT);
        scale(on, false);
    }

    private static void scale(ServerPlayer on, boolean small) {
        AttributeInstance a = on.getAttribute(Attributes.SCALE);
        if (a == null || a.hasModifier(SMALL) == small) return;
        if (small) a.addTransientModifier(new AttributeModifier(SMALL, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else a.removeModifier(SMALL);
    }

    @EventBusSubscriber(modid = Halcyon.MODID)
    static final class Ticks {
        @SubscribeEvent
        static void onTick(PlayerTickEvent.Post event) {
            if (!(event.getEntity() instanceof ServerPlayer on) || !on.isAlive()) return;
            CompoundTag kept = on.getPersistentData();
            int small = kept.getInt(SMALL_LEFT), nerves = kept.getInt(NERVES_LEFT);
            if (small > 0) {
                scale(on, small > 1);
                count(kept, SMALL_LEFT, small);
            }
            if (nerves <= 0) return;
            count(kept, NERVES_LEFT, nerves);
            RandomSource random = on.getRandom();
            if (random.nextInt(34) == 0 && !on.isPassenger()) jerk(on, random);
        }

        private static void count(CompoundTag kept, String what, int left) {
            if (left > 1) kept.putInt(what, left - 1);
            else kept.remove(what);
        }

        /** An arm flies out, the head snaps round, and now and then they have something else in their hand. Nothing is dropped. */
        private static void jerk(ServerPlayer on, RandomSource random) {
            on.swing(random.nextBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, true);
            on.connection.teleport(on.getX(), on.getY(), on.getZ(), on.getYRot() + (random.nextBoolean() ? 1 : -1) * (12 + random.nextInt(50)), Mth.clamp(on.getXRot() + random.nextInt(50) - 25, -90, 90), RelativeMovement.ALL);
            if (random.nextInt(3) == 0) {
                on.stopUsingItem();
                on.getInventory().selected = random.nextInt(9);
                on.connection.send(new ClientboundSetCarriedItemPacket(on.getInventory().selected));
            }
            if (random.nextInt(4) == 0) Tools.groan(on, 1);
        }
    }
}
