package com.halcyon.entity;

import com.halcyon.network.DealPayload;
import com.halcyon.network.ShopPayload;
import com.halcyon.registry.ModAttachments;
import com.halcyon.registry.ModEntities;
import com.halcyon.registry.ModSounds;
import com.halcyon.trade.Goods;
import com.halcyon.trade.Scrap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Whoever kept the stores of the Annex. It has grown fast to its place in the safe room, and its belly is the shop: it opens the front of itself when
 * somebody comes near. It takes scrap for points, which are each player's own, and lets go of what hangs on its ribs for them. There is no screen: see client/Stall.java.
 * Whoever hurts it finds the shop shut for a while. It takes a great deal, and what is left of it then stays where it grew: there is no shop there any more.
 */
public class Quartermaster extends Mob {
    /** Ticks. The clips in art/creatures/quartermaster.py have the same times. */
    public static final int EAT = 50, NO = 22;
    public static final byte EVENT_EAT = 79, EVENT_NO = 80;
    /** How often what you take off it is covered in slime. */
    public static float goopy = 0.35f;
    /** Only players count, and what they throw. */
    private static final int HEALTH = 20000;
    private static final int SHUT_FOR = 200, RESTOCK = 24000;
    private static final double NEAR = 6, REACH = 5;

    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(Quartermaster.class, EntityDataSerializers.BOOLEAN), COWERS = SynchedEntityData.defineId(Quartermaster.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<ItemStack> HELD = SynchedEntityData.defineId(Quartermaster.class, EntityDataSerializers.ITEM_STACK);

    private final List<Goods.Offer> offers = new ArrayList<>();
    /** Whoever is near, and how many points they knew they had when they were last told. */
    private final Map<ServerPlayer, Integer> customers = new HashMap<>();
    /** Counts how often the shelves have been filled, so that nobody buys what has just been replaced. */
    private int stock;
    private long filled;
    private float depth = 0.5f;
    private int cower, busy, breath = 60;
    private byte acting;

    /** Animation state, only used on the client. */
    public Object clientAnimation;
    public int clientActAge = 1000;
    public byte clientAct;

    public Quartermaster(EntityType<? extends Quartermaster> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1);
    }

    /**
     * Sees to it that one sits there. Does nothing if there is one already, a dead one too, or if it cannot be told yet, so this can be called again and again.
     * @param at the block it sits in, with a wall right behind it
     * @param facing where it looks, away from that wall
     * @param depth 0 on the top floor, 1 on the bottom one: how good its guns are
     */
    public static void keep(ServerLevel level, BlockPos at, Direction facing, float depth) {
        if (!level.isLoaded(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at)) || !level.getEntitiesOfClass(Quartermaster.class, new AABB(at).inflate(3)).isEmpty()) return;
        Quartermaster q = ModEntities.QUARTERMASTER.get().create(level);
        if (q == null) return;
        q.depth = Math.clamp(depth, 0, 1);
        q.sit(Vec3.atBottomCenterOf(at), facing.toYRot());
        level.addFreshEntity(q);
    }

    private void sit(Vec3 at, float yaw) {
        moveTo(at.x, at.y, at.z, yaw, 0);
        yBodyRot = yHeadRot = yBodyRotO = yHeadRotO = yaw;
    }

    /** Out of an egg: square to the walls, and looking at whoever broke it. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group) {
        if (reason == MobSpawnType.SPAWN_EGG && level.getNearestPlayer(this, 12) instanceof Player p)
            sit(Vec3.atBottomCenterOf(blockPosition()), Direction.getNearest(p.getX() - getX(), 0, p.getZ() - getZ()).toYRot());
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    // ------------------------------------------------------------------ what it shows

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OPEN, false);
        builder.define(COWERS, false);
        builder.define(HELD, ItemStack.EMPTY);
    }

    public boolean opened() {
        return entityData.get(OPEN);
    }

    public boolean cowers() {
        return entityData.get(COWERS);
    }

    /** What it is putting in its mouth. */
    public ItemStack held() {
        return entityData.get(HELD);
    }

    // ------------------------------------------------------------------ its day

    @Override
    public void tick() {
        super.tick();
        yBodyRot = yHeadRot = getYRot();
        setDeltaMovement(Vec3.ZERO);
        if (level().isClientSide) {
            clientActAge++;
            return;
        }
        if (!isAlive()) return;
        if (busy > 0 && --busy == 0) entityData.set(HELD, ItemStack.EMPTY);
        if (cower > 0 && --cower == 0) entityData.set(COWERS, false);
        if (tickCount % 5 == 0) {
            boolean near = cower == 0 && level().getNearestPlayer(getX(), getY(), getZ(), NEAR, e -> e.isAlive() && !e.isSpectator()) != null;
            if (near && (offers.isEmpty() || level().getGameTime() - filled >= RESTOCK) && customers.isEmpty()) fill();
            if (near != opened()) {
                entityData.set(OPEN, near);
                if (near) say(ModSounds.QUARTERMASTER_GREET.get(), 1);
            }
            customers.keySet().removeIf(p -> p.isRemoved() || !p.isAlive() || p.level() != level() || p.distanceTo(this) > NEAR + 2);
            if (near) for (Player p : level().players()) if (p instanceof ServerPlayer s && s.isAlive() && !s.isSpectator() && s.distanceTo(this) <= NEAR + 1 && !Objects.equals(customers.get(s), s.getData(ModAttachments.POINTS))) send(s);
        }
        if (--breath <= 0) {
            breath = 90 + random.nextInt(60);
            if (busy == 0) say(ModSounds.QUARTERMASTER_BREATH.get(), 0.6f);
        }
    }

    private void fill() {
        offers.clear();
        offers.addAll(Goods.roll(random, depth, level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(24)), registryAccess()));
        filled = level().getGameTime();
        stock++;
    }

    private void say(SoundEvent sound, float volume) {
        playSound(sound, volume, 0.95f + random.nextFloat() * 0.1f);
    }

    private void act(byte what, int ticks, ItemStack with) {
        if (busy > 0 && what == acting && ticks - busy < 12) return; // it has only so many hands
        acting = what;
        busy = ticks;
        entityData.set(HELD, with.copyWithCount(1));
        level().broadcastEntityEvent(this, what);
        say(what == EVENT_EAT ? ModSounds.QUARTERMASTER_EAT.get() : ModSounds.QUARTERMASTER_NO.get(), 0.9f);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_EAT || id == EVENT_NO) {
            clientAct = id;
            clientActAge = 0;
        } else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ trade

    private void send(ServerPlayer p) {
        customers.put(p, p.getData(ModAttachments.POINTS));
        PacketDistributor.sendToPlayer(p, new ShopPayload(getId(), p.getData(ModAttachments.POINTS), stock, List.copyOf(offers)));
    }

    public static void onDeal(DealPayload deal, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || !(p.level().getEntity(deal.merchant()) instanceof Quartermaster q)) return;
        if (!q.isAlive() || q.cower > 0 || p.distanceTo(q) > REACH + 1 || !q.customers.containsKey(p)) return;
        if (deal.buy()) q.buy(p, deal.stock(), deal.which());
        else q.take(p, deal.which());
        for (ServerPlayer c : List.copyOf(q.customers.keySet())) q.send(c);
    }

    private void buy(ServerPlayer p, int from, int which) {
        if (from != stock || which < 0 || which >= offers.size()) return;
        Goods.Offer offer = offers.get(which);
        int points = p.getData(ModAttachments.POINTS);
        if (offer.left() <= 0 || points < offer.price()) {
            act(EVENT_NO, NO, ItemStack.EMPTY);
            return;
        }
        p.setData(ModAttachments.POINTS, points - offer.price());
        offers.set(which, offer.less());
        ItemHandlerHelper.giveItemToPlayer(p, offer.item().copy());
        say(ModSounds.QUARTERMASTER_GIVE.get(), 0.9f);
        if (random.nextFloat() < goopy && toHand(p, offer.item())) PacketDistributor.sendToPlayer(p, new com.halcyon.network.GoopPayload(offer.item().copyWithCount(1)));
    }

    /** What has to be wiped has to be in their hand. False if they do not have it, because it fell to the floor. */
    private static boolean toHand(ServerPlayer p, ItemStack what) {
        Inventory all = p.getInventory();
        for (int i = 0; i < all.items.size(); i++) if (ItemStack.isSameItemSameComponents(all.items.get(i), what)) {
            if (Inventory.isHotbarSlot(i)) {
                all.selected = i;
                p.connection.send(new ClientboundSetCarriedItemPacket(i));
            } else {
                ItemStack was = all.getSelected();
                all.setItem(all.selected, all.items.get(i));
                all.setItem(i, was);
            }
            return true;
        }
        return false;
    }

    /** Scrap, and nothing else. */
    private void take(ServerPlayer p, int slot) {
        int worth = 0;
        ItemStack best = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            int each = Scrap.worth(stack);
            if (each == 0 || slot >= 0 && slot != i) continue;
            worth += each * stack.getCount();
            if (each > Scrap.worth(best)) best = stack.copy();
            p.getInventory().setItem(i, ItemStack.EMPTY);
        }
        if (worth == 0) return;
        p.setData(ModAttachments.POINTS, p.getData(ModAttachments.POINTS) + worth);
        act(EVENT_EAT, EAT, best);
    }

    // ------------------------------------------------------------------ what is done to it

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount); // commands
        if (level().isClientSide || !isAlive() || !(source.getEntity() instanceof Player)) return false;
        if (cower == 0) {
            say(ModSounds.QUARTERMASTER_HURT.get(), 1.2f);
            shut();
        }
        cower = SHUT_FOR;
        return super.hurt(source, amount);
    }

    private void shut() {
        entityData.set(COWERS, true);
        entityData.set(OPEN, false);
        entityData.set(HELD, ItemStack.EMPTY);
        busy = 0;
        customers.clear();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) discard();
        shut();
    }

    /** It is part of the wall, and stays there. */
    @Override
    protected void tickDeath() {
        if (deathTime < 20) deathTime++;
    }

    @Nullable @Override protected SoundEvent getHurtSound(DamageSource source) { return null; }
    @Override protected SoundEvent getDeathSound() { return ModSounds.QUARTERMASTER_HURT.get(); }
    @Override public float getVoicePitch() { return isDeadOrDying() ? 0.62f : 1; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ListTag list = new ListTag();
        for (Goods.Offer o : offers) list.add(o.save(registryAccess()));
        tag.put("Offers", list);
        tag.putFloat("Depth", depth);
        tag.putLong("Filled", filled);
        tag.putInt("Stock", stock);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (getAttributeBaseValue(Attributes.MAX_HEALTH) != HEALTH) { // from before it could be hurt
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
            setHealth(HEALTH);
        }
        offers.clear();
        for (Tag t : tag.getList("Offers", Tag.TAG_COMPOUND)) if (Goods.Offer.load(registryAccess(), (CompoundTag) t) instanceof Goods.Offer o) offers.add(o);
        if (tag.contains("Depth")) depth = tag.getFloat("Depth");
        filled = tag.getLong("Filled");
        stock = tag.getInt("Stock");
    }

    @Override protected void registerGoals() {}
    // nothing moves it
    @Override public void move(MoverType how, Vec3 by) {}
    @Override public void travel(Vec3 by) {}
    @Override public void knockback(double strength, double x, double z) {}
    @Override public void push(Entity other) {}
    @Override public void push(double x, double y, double z) {}
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return !isRemoved(); }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean startRiding(Entity vehicle, boolean force) { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) { return !(explosion.getIndirectSourceEntity() instanceof Player); }
    @Override public boolean displayFireAnimation() { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
}
