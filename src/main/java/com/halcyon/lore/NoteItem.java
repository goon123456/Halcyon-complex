package com.halcyon.lore;

import com.halcyon.registry.ModBlocks;
import com.halcyon.registry.ModComponents;
import com.halcyon.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A note in the hand. It counts as a map only so that the game holds it like one, in both hands or in one if the other is taken;
 * what is on it is drawn by client/Paper.java.
 */
public class NoteItem extends MapItem {
    public NoteItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String id) {
        ItemStack paper = new ItemStack(ModItems.NOTE.get());
        paper.set(ModComponents.NOTE.get(), id);
        if (Notes.of(id) == Notes.ID_CARD) { // looks and is called what it is
            paper.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(1));
            paper.set(net.minecraft.core.component.DataComponents.ITEM_NAME, Component.translatable("item.halcyon.note.id_card"));
        }
        return paper;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockPlaceContext to = new BlockPlaceContext(context);
        Level level = context.getLevel();
        Player player = context.getPlayer();
        String id = context.getItemInHand().get(ModComponents.NOTE.get());
        if (id == null || !to.canPlace() || player != null && !player.mayUseItemAt(to.getClickedPos(), to.getClickedFace(), context.getItemInHand())) return InteractionResult.PASS;
        BlockState state = ModBlocks.NOTE.get().getStateForPlacement(to);
        if (state == null) return InteractionResult.PASS;
        BlockPos pos = to.getClickedPos();
        if (level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            if (!level.setBlock(pos, state, 3) || !(level.getBlockEntity(pos) instanceof NoteEntity entity)) return InteractionResult.FAIL;
            entity.write(id);
            context.getItemInHand().consume(1, player);
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 0.7f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Nothing: what it says is on it. */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {}
}
