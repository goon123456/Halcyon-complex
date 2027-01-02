package com.halcyon.entity;

import com.halcyon.blood.Blood;
import com.halcyon.deco.Big;
import com.halcyon.graft.Graft;
import com.halcyon.graft.Grafts;
import com.halcyon.hunt.Clutch;
import com.halcyon.hunt.Down;
import com.halcyon.hunt.Prompts;
import com.halcyon.infection.Numb;
import com.halcyon.network.GorePayload;
import com.halcyon.network.SurgeryPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Somebody with eggs in them, on a table. A friend can cut them out, or they can do it themselves, which is a great deal worse. The game of it
 * is played in client/Operating.java; here is how much blood there is left, and what is done and what is not. Once it has begun there is no
 * getting up: either everything is out and it is closed again, or they bleed until nothing holds the eggs back.
 * The same table puts a piece of a boss into somebody who lies down with it in their hand, and takes one out of somebody whose hand is empty.
 */
public class Surgery extends Bound {
    /**
     * What they are on the table for: their eggs, or what has put them down, see hunt/Down.java. That is open already: both arteries have to be
     * clamped, what broke off in there has to come out, and it has to be closed. Without a table there is less time and it does them less good.
     */
    public enum Kind { EGGS, TABLE, FLOOR }

    /** Which of the places in client/Operating.java have nothing in them if it is not eggs. */
    private static final int NOTHING = 0b01010, ARTERIES = 0b11;
    private static final int LASTS_TABLE = 1500, LASTS_FLOOR = 1050, CLAMP_TICKS = 9;
    private static final float SLIP_FLOOR = 0.14f;
    /** However little blood somebody comes in with, there is a chance. Once for each time they go down. */
    private static final float CHANCE = 0.6f;
    private static final String TRIED = "HalcyonTried";
    public static final int EGGS = 5, STAPLES = 5;
    /** Ticks from full to empty, and what one slip costs: by a friend, and by themselves. */
    private static final int LASTS = 1500, LASTS_ALONE = 1360;
    private static final float SLIP = 0.11f, SLIP_ALONE = 0.15f;
    /** How much less a slip costs somebody who feels nothing, because they lie still. */
    private static final float STILL = 0.4f;
    /** Nobody is quicker than this. */
    private static final int CUT_TICKS = 30, EGG_TICKS = 8, STAPLE_TICKS = 4;
    private static final double REACH = 4.5;
    private static final EntityDataAccessor<Float> CUT = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.FLOAT), FROM = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.FLOAT), VITALS = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> OUT = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT), CLOSED = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT),
            HANDS = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT), KIND = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT), PART = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT), CLAMPED = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT), RULED = SynchedEntityData.defineId(Surgery.class, EntityDataSerializers.INT);
    /** What an operator can make of it on the floor that is their own, see lift/Practice: nothing, that it works, or that it does not. */
    public static final int FREE = 0, WORKS = 1, FAILS = 2;
    public static final ResourceKey<DamageType> BLED = ResourceKey.create(Registries.DAMAGE_TYPE, com.halcyon.Halcyon.id("bled_out"));

    private int handled, begun, slipped;
    /** Only where it is drawn: how far it is held apart. */
    public float clientOpen;
    private float clientOpenOld;

    public Surgery(EntityType<? extends Surgery> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CUT, 0f);
        builder.define(FROM, 0f);
        builder.define(VITALS, 1f);
        builder.define(OUT, 0);
        builder.define(CLOSED, 0);
        builder.define(HANDS, 0);
        builder.define(KIND, 0);
        builder.define(CLAMPED, 0);
        builder.define(PART, 0);
        builder.define(RULED, FREE);
    }

    /** 0 to 1: how far along the line they are open. */
    public float cut() { return entityData.get(CUT); }
    /** Where what is cut begins, from 0 at the head of the line to 1. */
    public float from() { return cut() >= 1 ? 0 : entityData.get(FROM); }
    public float vitals() { return entityData.get(VITALS); }
    public boolean out(int egg) { return (entityData.get(OUT) & 1 << egg) != 0; }
    public boolean closed(int staple) { return (entityData.get(CLOSED) & 1 << staple) != 0; }
    public boolean cutOpen() { return cut() > 0; }
    public Kind kind() { return Kind.values()[entityData.get(KIND)]; }
    /** Somebody who is down, and not somebody with eggs. */
    public boolean wound() { return kind() != Kind.EGGS; }
    /** Whether there was never anything there. */
    public boolean nothing(int egg) { return wound() && (NOTHING & 1 << egg) != 0; }
    public boolean clamped(int artery) { return (entityData.get(CLAMPED) & 1 << artery) != 0; }
    /** Nothing left to do in there but to close it. */
    public boolean ready() { return empty() && (!wound() || entityData.get(CLAMPED) == ARTERIES); }
    /** Nothing is left to do in there. With a part, the first of the eggs stands for it, and the others for the cords of one that goes in behind. */
    public boolean empty() { return entityData.get(OUT) == (1 << steps()) - 1; }
    private int steps() { return part() == Graft.NONE || behind() ? EGGS : 1; }
    /** An arm does not come out of a belly. They lie on their face, and it is hung on the spine, and every cord of it on the right one of theirs. */
    public boolean behind() { return part() == Graft.LONG_ARM; }
    /** The arm goes in before its cords, and comes out after them. */
    private boolean early(int i) {
        if (!behind()) return false;
        return putsIn() ? i > 0 && !out(0) : i == 0 && entityData.get(OUT) != (1 << EGGS) - 2;
    }
    /** The piece of a boss that this is about, or NONE when it is about eggs. */
    public Graft part() { return Graft.values()[Math.abs(entityData.get(PART))]; }
    /** It goes in, and does not come out. */
    public boolean putsIn() { return entityData.get(PART) > 0; }
    /** The id of whoever has the scalpel. */
    public int hands() { return entityData.get(HANDS); }
    public int ruled() { return entityData.get(RULED); }

    /** 0 to 1: how far it is held apart. */
    public float open(float partial) { return net.minecraft.util.Mth.lerp(partial, clientOpenOld, clientOpen); }

    @Override public boolean lying() { return true; }
    @Override protected boolean holds() { return cutOpen() && (!wound() || Down.is(occupant())); }

    // ------------------------------------------------------------------ the table

    private static boolean table(BlockState state) {
        return state.is(ModBlocks.GURNEY.get()) || state.is(ModBlocks.OPERATING_TABLE.get());
    }

    private static boolean tray(Level level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, 2, 4))) if (level.getBlockState(p).is(ModBlocks.SURGICAL_TRAY.get())) return true;
        return false;
    }

    /** A table has been used. With a gun in hand TaCZ only lets this through for blocks in its own list, which these are in. */
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockState state = level.getBlockState(event.getPos());
        Player player = event.getEntity();
        if (!table(state) || player.isSpectator() || player.isPassenger()) return;
        BlockPos at = state.getBlock() instanceof Big big ? big.origin(state, event.getPos()) : event.getPos();
        Direction head = state.hasProperty(Big.FACING) ? state.getValue(Big.FACING) : Direction.NORTH;
        double top = Math.max(0.3, state.getShape(level, event.getPos()).max(Direction.Axis.Y));
        Vec3 middle = Vec3.atBottomCenterOf(at).add(-0.5 * head.getStepX(), top, -0.5 * head.getStepZ());
        Surgery there = level.getEntitiesOfClass(Surgery.class, new net.minecraft.world.phys.AABB(middle, middle).inflate(0.8), s -> s.occupant() != null).stream().findFirst().orElse(null);
        if (there != null && injects(there, player)) return; // the hand does it
        if (player.isShiftKeyDown() && (there == null || !there.wound())) return;
        Fallen held = Down.held(player);
        Graft part = there != null || held != null || Clutch.has(player) ? Graft.NONE : Graft.of(player.getMainHandItem());
        boolean in = part != Graft.NONE;
        if (there == null && !in && held == null && !Clutch.has(player) && player.getMainHandItem().isEmpty()) part = Grafts.of(player);
        if (there == null && part == Graft.NONE && held == null && !Clutch.has(player)) return;
        if (there == null && !level.getEntitiesOfClass(Player.class, new net.minecraft.world.phys.AABB(middle, middle).inflate(0.6), Player::isPassenger).isEmpty()) return; // the Surgeon has somebody on it
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (event.getHand() != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer who)) return;
        if (there != null && who.isShiftKeyDown()) there.lift(who);
        else if (there != null) there.takeUp(who);
        else if (held != null && held.asleep()) {
            if (com.halcyon.surgeon.Tools.may(who)) held.strap(middle, head.getOpposite().toYRot());
        }
        else if (held != null) {
            if (tray(level, at)) held.operate(middle, head.getOpposite().toYRot(), Kind.TABLE, null);
            else level.playSound(null, at, ModSounds.GORE_DROP.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1); // nothing here to do it with
        }
        else if (covered(who)) level.playSound(null, at, SoundEvents.ARMOR_EQUIP_IRON.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, 0.8f); // nobody can cut through that
        else if (!tray(level, at)) level.playSound(null, at, ModSounds.EGGS_SQUIRM.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1); // nothing here to cut with
        else {
            Surgery s = lieDown(who, middle, head.getOpposite().toYRot());
            if (s == null || part == Graft.NONE) return;
            s.entityData.set(PART, in ? part.ordinal() : -part.ordinal());
            if (in) who.getMainHandItem().shrink(1); // it lies in the dish
        }
    }

    /** Somebody is in the way of a table that is looked at. True if it was used all the same. */
    public static boolean past(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (!(player.pick(player.blockInteractionRange(), 1, false) instanceof net.minecraft.world.phys.BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return false;
        var use = new PlayerInteractEvent.RightClickBlock(player, event.getHand(), hit.getBlockPos(), hit);
        onUse(use);
        if (!use.isCanceled()) return false;
        event.setCanceled(true);
        event.setCancellationResult(use.getCancellationResult());
        return true;
    }

    /** They have an injector in their hand that is for whoever lies there. */
    private static boolean injects(Surgery on, Player who) {
        ItemStack with = who.getMainHandItem();
        return !who.isShiftKeyDown() && com.halcyon.infection.AdrenalineItem.ready(with) && (on.wound() || with.getItem() instanceof com.halcyon.infection.MorphineItem);
    }

    /** What is done to them hurts, if they feel it. */
    private static void hurts(ServerPlayer on, boolean scream, float volume, float pitch) {
        Numb.cry(on, scream ? ModSounds.ENDING_SCREAM.get() : ModSounds.ENDING_SQUEEZED.get(), ModSounds.ENDING_BREATH.get(), volume, pitch);
    }

    /** A chestplate, or anything else worn there. */
    private static boolean covered(Player who) {
        return !who.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
    }

    /** For checks too. */
    @Nullable
    public static Surgery lieDown(ServerPlayer who, Vec3 middle, float yaw) {
        Surgery s = ModEntities.SURGERY.get().create(who.serverLevel());
        if (s == null) return null;
        s.moveTo(middle.x, middle.y, middle.z, yaw, 0);
        who.serverLevel().addFreshEntity(s);
        who.stopUsingItem();
        who.startRiding(s, true);
        return s;
    }

    /** Somebody who is down, on a table or where they are. hands: who begins at once, or null. */
    static void lieDown(ServerPlayer who, Vec3 middle, float yaw, Kind kind, @Nullable ServerPlayer hands) {
        Surgery s = ModEntities.SURGERY.get().create(who.serverLevel());
        if (s == null) return;
        s.moveTo(middle.x, middle.y, middle.z, yaw, 0);
        s.entityData.set(KIND, kind.ordinal());
        s.entityData.set(CUT, 1f);
        s.entityData.set(OUT, NOTHING);
        boolean first = !who.getPersistentData().getBoolean(TRIED);
        who.getPersistentData().putBoolean(TRIED, true);
        s.entityData.set(VITALS, Mth.clamp(who.getData(ModAttachments.BLEEDING) / (float) Down.full(), first ? CHANCE : 0.02f, 1));
        who.serverLevel().addFreshEntity(s);
        who.startRiding(s, true);
        hurts(who, false, 1.8f, 1);
        if (hands != null) s.takeUp(hands);
    }

    /** They have gone down again since. */
    public static void again(ServerPlayer who) {
        who.getPersistentData().remove(TRIED);
    }

    /** Off it again, over the shoulder of whoever crouches to lift them. */
    private void lift(ServerPlayer by) {
        if (!(occupant() instanceof ServerPlayer on) || hands() != 0 || !can(by) || Down.held(by) != null) return;
        keep(on);
        letOff();
        discard();
        Fallen f = Fallen.lay(on, position());
        if (f != null) f.take(by, true);
    }

    /** What is left in them, for when they are not here any more. */
    private void keep(ServerPlayer on) {
        on.setData(ModAttachments.BLEEDING, Math.max(1, Math.round(vitals() * Down.full())));
    }

    @Override
    public boolean isPickable() {
        return occupant() != null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player == occupant() || injects(this, player)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer who && hand == InteractionHand.MAIN_HAND) {
            if (wound() && who.isShiftKeyDown()) lift(who);
            else takeUp(who);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ------------------------------------------------------------------ the hand with the scalpel in it

    private boolean can(ServerPlayer who) {
        return who.isAlive() && !who.isSpectator() && (who == occupant() || !who.isPassenger() && who.distanceToSqr(this) < REACH * REACH);
    }

    private void takeUp(ServerPlayer who) {
        if (!can(who) || Down.is(who) || Down.held(who) != null) return; // nobody closes themselves
        ServerPlayer other = level().getEntity(hands()) instanceof ServerPlayer p && p != who && can(p) ? p : null;
        if (other != null && other != occupant()) return; // a friend takes it out of their hand, but not the other way round
        if (other != null) PacketDistributor.sendToPlayer(other, new SurgeryPayload(getId(), SurgeryPayload.Act.PUT_DOWN, 0));
        entityData.set(HANDS, who.getId());
        begun = tickCount;
        PacketDistributor.sendToPlayer(who, new SurgeryPayload(getId(), SurgeryPayload.Act.TAKE_UP, 0));
    }

    /** For checks: the nearest table there is. */
    @Nullable
    static BlockPos nearest(ServerPlayer by) {
        for (BlockPos p : BlockPos.betweenClosed(by.blockPosition().offset(-5, -1, -5), by.blockPosition().offset(5, 2, 5))) if (table(by.level().getBlockState(p))) return p.immutable();
        return null;
    }

    /** For checks: puts a friend who is not really there on the nearest table. */
    public static void check(ServerPlayer friend) {
        BlockPos p = nearest(friend);
        if (p != null) onUse(new PlayerInteractEvent.RightClickBlock(friend, InteractionHand.MAIN_HAND, p, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false)));
    }

    /** For checks: a friend who is not really there does the whole of it, well or badly. Call it every tick. */
    public static void check(ServerPlayer friend, boolean well) {
        for (Surgery s : friend.level().getEntitiesOfClass(Surgery.class, friend.getBoundingBox().inflate(6))) {
            if (s.hands() != friend.getId()) s.takeUp(friend);
            else if (s.cut() < 1) s.act(friend, SurgeryPayload.Act.CUT, s.cut() + 0.03f);
            else if (!well) s.act(friend, SurgeryPayload.Act.SLIP, 0);
            else if (s.tickCount - s.handled >= 13) {
                if (s.wound() && !s.clamped(0)) s.act(friend, SurgeryPayload.Act.CLAMP, 0);
                else if (s.wound() && !s.clamped(1)) s.act(friend, SurgeryPayload.Act.CLAMP, 1);
                else
                if (!s.empty()) for (int i = 0; i < EGGS; i++) { if (!s.out(i) && !s.early(i)) { s.act(friend, SurgeryPayload.Act.EGG, i); break; } }
                else for (int i = 0; i < STAPLES; i++) if (!s.closed(i)) { s.act(friend, SurgeryPayload.Act.STAPLE, i); break; }
            }
        }
    }

    public static void onAct(SurgeryPayload act, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer who) || !(who.level().getEntity(act.table()) instanceof Surgery s) || !Float.isFinite(act.value())) return;
            if (act.act() == SurgeryPayload.Act.RULE) s.rule(who, (int) act.value());
            else s.act(who, act.act(), act.value());
        });
    }

    private void rule(ServerPlayer by, int how) {
        if (!by.hasPermissions(2) || !com.halcyon.lift.Practice.on(level()) || how < FREE || how > FAILS || occupant() == null) return;
        entityData.set(RULED, how);
        com.halcyon.Halcyon.LOGGER.info("PRACTICE {} makes the surgery on {} {}", by.getScoreboardName(), occupant().getScoreboardName(), how == WORKS ? "work" : how == FAILS ? "fail" : "free again");
    }

    /** It goes on by itself, towards what has been made of it, whatever the hands do. */
    private void ruled(ServerPlayer on) {
        boolean works = ruled() == WORKS;
        if (cut() < 1 && (works || cut() < 0.35f)) {
            if (tickCount % 3 != 0) return;
            if (!cutOpen()) {
                hurts(on, true, 1.9f, 1.05f);
                Prompts.cancel(this);
            }
            entityData.set(CUT, Math.min(1, cut() + 0.1f));
            playSound(ModSounds.SURGERY_CUT.get(), 1, 0.95f + random.nextFloat() * 0.1f);
            bleed(on, 5);
            if (cut() >= 1) playSound(ModSounds.GORE_STRETCH.get(), 1.2f, 1.1f);
            return;
        }
        if (!works) {
            slip(on, false);
            return;
        }
        if (tickCount - handled < 9) return;
        handled = tickCount;
        for (int i = 0; wound() && i < 2; i++) if (!clamped(i)) {
            clamp(on, i);
            return;
        }
        for (int i = 0; i < steps(); i++) if (!out(i) && !early(i)) {
            pull(on, i);
            return;
        }
        for (int i = 0; i < STAPLES; i++) if (!closed(i)) {
            staple(on, on, i);
            return;
        }
    }

    private void pull(ServerPlayer on, int i) {
        entityData.set(OUT, entityData.get(OUT) | 1 << i);
        playSound(ModSounds.SURGERY_PULL.get(), 1.3f, 0.95f + random.nextFloat() * 0.1f);
        bleed(on, 6);
        if (i % 2 == 0) hurts(on, false, 1.7f, 1.05f);
    }

    private void staple(ServerPlayer on, ServerPlayer by, int i) {
        entityData.set(CLOSED, entityData.get(CLOSED) | 1 << i);
        playSound(ModSounds.SURGERY_STAPLE.get(), 1.2f, 0.95f + random.nextFloat() * 0.1f);
        if (entityData.get(CLOSED) == (1 << STAPLES) - 1) saved(on, by);
    }

    private void clamp(ServerPlayer on, int i) {
        entityData.set(CLAMPED, entityData.get(CLAMPED) | 1 << i);
        playSound(ModSounds.SURGERY_STAPLE.get(), 1.1f, 0.72f + random.nextFloat() * 0.06f);
        bleed(on, 4);
        hurts(on, false, 1.7f, 1.05f);
    }

    private void slip(ServerPlayer on, boolean alone) {
        if (tickCount - slipped < (ruled() == FAILS ? 12 : 8)) return;
        slipped = tickCount;
        playSound(ModSounds.SURGERY_SLIP.get(), 1.4f, 0.95f + random.nextFloat() * 0.1f);
        hurts(on, true, 1.8f, 1.12f);
        bleed(on, 14);
        lose(on, ruled() == FAILS ? SLIP_ALONE : (alone ? SLIP_ALONE : kind() == Kind.FLOOR ? SLIP_FLOOR : SLIP) * (1 - STILL * Numb.of(on)));
    }

    private void act(ServerPlayer who, SurgeryPayload.Act act, float value) {
        if (!(occupant() instanceof ServerPlayer on) || !can(who)) return;
        if (act == SurgeryPayload.Act.TAKE_UP) {
            takeUp(who);
            return;
        }
        if (who.getId() != hands()) return;
        int since = tickCount - handled, i = (int) value;
        switch (act) {
            case CUT -> {
                if (cut() >= 1 || value <= cut() || value > (tickCount - begun + 6) / (float) CUT_TICKS + 0.05f) return;
                if (!cutOpen()) {
                    hurts(on, true, 1.9f, 1.05f);
                    Prompts.cancel(this);
                }
                entityData.set(CUT, Math.min(1, value));
                if (since < 5) return;
                handled = tickCount;
                playSound(ModSounds.SURGERY_CUT.get(), 1, 0.95f + random.nextFloat() * 0.1f);
                bleed(on, 5);
                if (cut() >= 1) {
                    playSound(ModSounds.GORE_STRETCH.get(), 1.2f, 1.1f);
                    hurts(on, false, 1.8f, 1);
                }
            }
            case NICK -> {
                if (cut() < 1 && value >= 0 && value <= 1 && (!cutOpen() || value < from())) entityData.set(FROM, value);
            }
            case EGG -> {
                if (cut() < 1 || i < 0 || i >= steps() || out(i) || early(i) || since < EGG_TICKS) return;
                handled = tickCount;
                pull(on, i);
            }
            case STAPLE -> {
                if (!ready() || i < 0 || i >= STAPLES || closed(i) || since < STAPLE_TICKS) return;
                handled = tickCount;
                if (ruled() == FAILS) slip(on, who == on);
                else staple(on, who, i);
            }
            case CLAMP -> {
                if (!wound() || i < 0 || i > 1 || clamped(i) || since < CLAMP_TICKS) return;
                handled = tickCount;
                clamp(on, i);
            }
            case SLIP -> {
                if (cutOpen() && ruled() != WORKS) slip(on, who == on);
            }
            case PUT_DOWN -> entityData.set(HANDS, 0);
            default -> {}
        }
    }

    private void bleed(ServerPlayer on, float amount) {
        Blood.burst((ServerLevel) level(), belly().add(0, 0.05, 0), new Vec3(random.nextGaussian() * 0.15, 0.35, random.nextGaussian() * 0.15), amount, Blood.Kind.RED);
        PacketDistributor.sendToPlayer(on, new GorePayload(Math.min(0.5f, amount * 0.03f)));
    }

    private void lose(ServerPlayer on, float by) {
        if (ruled() == WORKS) return;
        entityData.set(VITALS, Math.max(0, vitals() - by));
        if (vitals() > 0) return;
        if (kind() != Kind.FLOOR) playSound(ModSounds.SURGERY_FLAT.get(), 1.6f, 1);
        putDown();
        if (wound()) {
            letOff();
            on.setPos(position());
            discard();
            Down.die(on);
            return;
        }
        if (part() == Graft.NONE || Clutch.has(on)) {
            Clutch.end(on);
            Weaverling.hatch(on);
        } else on.hurt(InnerHarm.of(BLED, on), Float.MAX_VALUE);
    }

    /** Nobody goes on cutting while something is at them. */
    static void knock(net.minecraft.world.entity.LivingEntity who) {
        if (who instanceof ServerPlayer p) for (Surgery s : p.level().getEntitiesOfClass(Surgery.class, p.getBoundingBox().inflate(5), s -> s.hands() == p.getId() && s.occupant() != p)) s.putDown();
    }

    private void putDown() {
        if (level().getEntity(hands()) instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, new SurgeryPayload(getId(), SurgeryPayload.Act.PUT_DOWN, 0));
        entityData.set(HANDS, 0);
    }

    /** Out, and closed. */
    private void saved(ServerPlayer on, ServerPlayer by) {
        if (wound()) {
            putDown();
            Down.end(on, kind() == Kind.TABLE ? 8 : 4);
            Ending.voice(on, ModSounds.ENDING_GASP.get(), 1.8f, 1);
            letGo();
            discard();
            return;
        }
        Graft part = part(), had = Grafts.of(on);
        if (part == Graft.NONE) Clutch.end(on);
        else {
            Grafts.set(on, putsIn() ? part : Graft.NONE);
            entityData.set(PART, 0);
            if (had != Graft.NONE) give(on, had);
        }
        putDown();
        on.setHealth(Math.max(on.getHealth(), Math.min(on.getMaxHealth(), 6)));
        on.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 20, 0, false, false));
        on.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 12, 0, false, false));
        Ending.voice(on, ModSounds.ENDING_GASP.get(), 1.8f, 1);
        entityData.set(CUT, 0f);
        entityData.set(FROM, 0f);
        letGo();
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            clientOpenOld = clientOpen;
            clientOpen = net.minecraft.util.Mth.clamp(clientOpen + (cut() < 1 || ready() ? -0.08f : 0.07f), 0, 1);
            return;
        }
        if (!(occupant() instanceof ServerPlayer on) || !on.isAlive() || (wound() ? !Down.is(on) : part() == Graft.NONE && !Clutch.has(on) && !cutOpen())) {
            putDown();
            back(occupant());
            letGo();
            discard();
            return;
        }
        if (covered(on)) { // put on since, so it comes off again
            ItemStack worn = on.getItemBySlot(EquipmentSlot.CHEST);
            on.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            on.getInventory().placeItemBackInInventory(worn);
        }
        if (hands() != 0 && !(level().getEntity(hands()) instanceof ServerPlayer p && can(p))) putDown();
        if (ruled() != FREE) {
            ruled(on);
            if (isRemoved() || occupant() != on) return;
        }
        if (!cutOpen()) return;
        if (wound()) {
            waits(on);
            return;
        }
        boolean alone = hands() == 0 || hands() == on.getId();
        int beat = 10 + (int) (18 * vitals());
        if (tickCount % beat == 0) playSound(ModSounds.SURGERY_BEEP.get(), 0.7f, vitals() < 0.35f ? 1.15f : 1);
        if (tickCount % 30 == 0) bleed(on, 2);
        lose(on, (behind() ? 0.62f : 1) / (alone ? LASTS_ALONE : LASTS)); // there is more to do on a back
    }

    private static void give(ServerPlayer to, Graft part) {
        ItemStack stack = part.item();
        if (!to.getInventory().add(stack)) to.drop(stack, false);
    }

    /** What did not get in is theirs again, or lies there. */
    private void back(@Nullable Player to) {
        if (!putsIn()) return;
        Graft part = part();
        entityData.set(PART, 0);
        if (to instanceof ServerPlayer p && p.isAlive()) give(p, part);
        else spawnAtLocation(part.item());
    }

    /** They have got up again, or thought better of it. */
    @Override
    protected void removePassenger(net.minecraft.world.entity.Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide && passenger instanceof Player p) back(p);
    }

    /** Somebody who is down: slow while nobody does anything, and faster while an artery runs. */
    private void waits(ServerPlayer on) {
        boolean worked = hands() != 0, table = kind() == Kind.TABLE;
        int open = 2 - Integer.bitCount(entityData.get(CLAMPED));
        int beat = 10 + (int) (18 * vitals());
        if (table && tickCount % beat == 0) playSound(ModSounds.SURGERY_BEEP.get(), 0.7f, vitals() < 0.35f ? 1.15f : 1);
        if (tickCount % (open > 0 ? 14 : 40) == 0) bleed(on, open > 0 ? 3 : 1.5f);
        if (tickCount % 20 == 0) keep(on);
        on.setHealth(Math.min(on.getHealth(), 1));
        float rate = worked ? (1 + 0.5f * open) / (table ? LASTS_TABLE : LASTS_FLOOR) : (table ? 0.5f : 1) / Down.full();
        if (!worked && !Down.hope(on, 400)) rate = 3f / Down.full();
        if (givesUp(on) && !worked) rate = 15f / Down.full(); // they let go
        lose(on, rate);
    }

    /** Gone, and the wound with them. What is left in there does not wait for five minutes any more. */
    @Override
    protected void left(Player p) {
        if (wound() && p instanceof ServerPlayer who) {
            keep(who);
            putDown();
        } else if (cutOpen() && p instanceof ServerPlayer who && Clutch.has(who)) Clutch.set(who, Math.min(Clutch.left(who), 600));
        super.left(p);
    }
}
