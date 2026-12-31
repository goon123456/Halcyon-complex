package com.halcyon.trade;

import com.halcyon.Halcyon;
import com.halcyon.facility.Annex;
import com.halcyon.registry.ModItems;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/** What people left behind down there. It is good for one thing: the Quartermaster takes it for points. */
public enum Scrap {
    BENT_CUTLERY(3, 10, 3), DEAD_BATTERIES(5, 10, 4), COPPER_WIRE(8, 9, 6), CRACKED_WATCH(14, 7, 6), CIRCUIT_BOARD(18, 5, 8), GOLD_TOOTH(22, 4, 7), BROKEN_CAMERA(28, 3, 6),
    GLASS_EYE(34, 2, 6), WORN_RING(45, 1.5f, 5), PACEMAKER(60, 0.8f, 4), SERVICE_MEDAL(75, 0.5f, 3), JAR_OF_TEETH(95, 0.3f, 2.5f), LACQUERED_JAW(130, 0.1f, 1.5f), BEATING_HEART(200, 0.04f, 0.8f);

    public final int worth;
    /** How common it is on the top floor, and on the bottom one. */
    private final float above, below;

    Scrap(int worth, float above, float below) {
        this.worth = worth;
        this.above = above;
        this.below = below;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** @param depth 0 on the top floor, 1 on the bottom one */
    public static Scrap roll(RandomSource random, float depth) {
        float all = 0;
        for (Scrap s : values()) all += Mth.lerp(depth, s.above, s.below);
        float at = random.nextFloat() * all;
        for (Scrap s : values()) if ((at -= Mth.lerp(depth, s.above, s.below)) < 0) return s;
        return BENT_CUTLERY;
    }

    /** What one of these is worth. 0 for anything else. */
    public static int worth(ItemStack stack) {
        return stack.getItem() instanceof Thing t ? t.scrap.worth : 0;
    }

    public static final class Thing extends Item {
        public final Scrap scrap;

        public Thing(Scrap scrap) {
            super(new Properties().stacksTo(16).rarity(scrap.worth >= 95 ? Rarity.RARE : scrap.worth >= 34 ? Rarity.UNCOMMON : Rarity.COMMON));
            this.scrap = scrap;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.halcyon." + scrap.id() + ".about").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            lines.add(stack.getCount() > 1 ? Component.translatable("halcyon.scrap.worth_all", scrap.worth, scrap.worth * stack.getCount()).withStyle(ChatFormatting.GOLD)
                    : Component.translatable("halcyon.scrap.worth", scrap.worth).withStyle(ChatFormatting.GOLD));
        }
    }

    /**
     * Puts scrap in the boxes of the facility: every loot table of ours whose name begins with "annex/", so a new floor has some without
     * anybody seeing to it. Those that begin with "annex/vault_" have more.
     */
    public static final class InBoxes extends LootModifier {
        public static final MapCodec<InBoxes> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i).apply(i, InBoxes::new));
        private static final float CHANCE = 0.22f, SECOND = 0.25f, IN_VAULTS = 0.75f;

        public InBoxes(LootItemCondition[] conditions) {
            super(conditions);
        }

        @Override
        protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
            ResourceLocation table = context.getQueriedLootTableId();
            if (!table.getNamespace().equals(Halcyon.MODID) || !table.getPath().startsWith("annex/")) return loot;
            boolean vault = table.getPath().startsWith("annex/vault_");
            RandomSource random = context.getRandom();
            if (random.nextFloat() >= (vault ? IN_VAULTS : CHANCE)) return loot;
            float depth = context.getParamOrNull(LootContextParams.ORIGIN) instanceof net.minecraft.world.phys.Vec3 at ? Annex.depth(context.getLevel(), BlockPos.containing(at)) : 0;
            for (int n = vault ? 1 + random.nextInt(3) : random.nextFloat() < SECOND ? 2 : 1; n > 0; n--) loot.add(new ItemStack(ModItems.SCRAP.get(roll(random, vault ? Math.min(1, depth + 0.2f) : depth)).get()));
            return loot;
        }

        @Override
        public MapCodec<? extends IGlobalLootModifier> codec() {
            return CODEC;
        }
    }
}
