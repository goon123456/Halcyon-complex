package com.halcyon.lore;

import com.halcyon.deco.Fixture;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;

/** A piece of paper on a wall or a table. Whoever uses it takes it into the hand. */
public class NoteBlock extends Fixture implements EntityBlock {
    public NoteBlock(Properties properties) {
        super(properties, Shapes.box(.24, 0, .18, .76, .03, .82), false);
    }

    private static boolean scratched(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof NoteEntity entity && entity.note() != null && entity.note().scratched();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (scratched(level, pos)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof NoteEntity entity) {
            ItemStack paper = NoteItem.of(entity.id());
            if (!level.removeBlock(pos, false)) return InteractionResult.FAIL;
            if (player.getMainHandItem().isEmpty()) player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, paper);
            else if (!player.getInventory().add(paper)) player.drop(paper, false);
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 0.9f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return scratched(level, pos) ? 0 : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof NoteEntity entity && !(entity.note() != null && entity.note().scratched()) ? List.of(NoteItem.of(entity.id())) : List.of();
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof NoteEntity entity ? NoteItem.of(entity.id()) : ItemStack.EMPTY;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NoteEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }
}
