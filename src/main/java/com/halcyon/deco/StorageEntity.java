package com.halcyon.deco;

import com.halcyon.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 27 slots, and how far the door, lid or drawer stands open. */
public class StorageEntity extends RandomizableContainerBlockEntity {
    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private boolean wide;
    private float open, before;
    /** A Lodger is in here. Only the server knows. */
    private boolean lodged;
    /** It, while it is to be seen. */
    @javax.annotation.Nullable public com.halcyon.entity.Lodger out;
    private int held, twitch;
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            sound(kind().open);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            sound(kind().close);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int was, int now) {
            level.blockEvent(pos, state.getBlock(), 1, now);
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof ChestMenu menu && menu.getContainer() == StorageEntity.this;
        }
    };

    public StorageEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.STORAGE.get(), pos, state);
    }

    public Storage.Kind kind() {
        return ((Storage) getBlockState().getBlock()).kind();
    }

    private void sound(SoundEvent sound) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.5f, kind().pitch * (0.95f + level.random.nextFloat() * 0.1f));
    }

    void move() {
        before = open;
        boolean forced = held > 0;
        if (forced) held--;
        if (twitch > 0) twitch--;
        open = Mth.clamp(open + (forced ? 0.34f : wide ? 0.12f : kind() == Storage.Kind.LOCKER && slams ? -0.28f : -0.12f), 0, 1);
        if (forced) slams = true;
        else if (open == 0) slams = false;
    }

    /** 0 shut, 1 open. */
    public float open(float partial) {
        float t = Mth.lerp(partial, before, open);
        t = t * t * (3 - 2 * t);
        return twitch > 0 ? Math.max(t, 0.045f * Math.abs(Mth.sin((twitch - partial) * 1.5f)) * twitch / 9) : t;
    }

    private boolean slams;

    /** On the client: something keeps the door open for the next tick. */
    public void hold() {
        held = 2;
    }

    public boolean lodged() {
        return lodged;
    }

    public void lodge(boolean in) {
        if (lodged == in) return;
        lodged = in;
        setChanged();
    }

    public boolean busy() {
        return out != null && !out.isRemoved() && out.isAlive();
    }

    /** The door moves a little by itself. */
    public void twitch() {
        if (level != null) level.blockEvent(worldPosition, getBlockState().getBlock(), 2, 0);
    }

    /** Someone opens it. Gives whether that was the last thing they did. */
    boolean answers(Player player) {
        if (busy()) return true;
        return lodged && player instanceof net.minecraft.server.level.ServerPlayer who && com.halcyon.entity.Lodger.take(this, who);
    }

    @Override
    public boolean triggerEvent(int id, int value) {
        if (id == 2) {
            twitch = 9;
            return true;
        }
        if (id != 1) return super.triggerEvent(id, value);
        wide = value > 0;
        return true;
    }

    @Override
    public void startOpen(Player player) {
        if (!remove && !player.isSpectator()) openers.incrementOpeners(player, level, worldPosition, getBlockState());
    }

    @Override
    public void stopOpen(Player player) {
        if (!remove && !player.isSpectator()) openers.decrementOpeners(player, level, worldPosition, getBlockState());
    }

    /** Someone may have left without closing it. */
    void recheck() {
        if (!remove) openers.recheckOpeners(level, worldPosition, getBlockState());
    }

    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return ChestMenu.threeRows(id, inventory, this);
    }

    @Override
    public int getContainerSize() {
        return 27;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (lodged) tag.putBoolean("Lodger", true);
        if (!trySaveLootTable(tag)) ContainerHelper.saveAllItems(tag, items, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lodged = tag.getBoolean("Lodger");
        items = NonNullList.withSize(27, ItemStack.EMPTY);
        if (!tryLoadLootTable(tag)) ContainerHelper.loadAllItems(tag, items, registries);
    }
}
