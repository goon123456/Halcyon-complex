package com.halcyon.client;

import com.halcyon.Halcyon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** The diving suit as it is worn: it is one item where a chestplate goes, but it covers head, arms and legs too, and has the tank on its back. */
public final class DivingSuitLook implements IClientItemExtensions {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Halcyon.id("diving_suit"), "main");
    private HumanoidModel<LivingEntity> model;

    public static LayerDefinition layer() {
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(0.42f), 0);
        mesh.getRoot().getChild("head").addOrReplaceChild("helmet", CubeListBuilder.create().texOffs(0, 32).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(0.95f)), PartPose.ZERO);
        mesh.getRoot().getChild("body").addOrReplaceChild("tank", CubeListBuilder.create().texOffs(32, 32).addBox(-2.5f, 0.5f, 2.6f, 5, 10, 4, new CubeDeformation(0.1f))
                .texOffs(50, 32).addBox(-1, -1.2f, 3.6f, 2, 2, 2), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public Model getGenericArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        if (model == null) model = new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(LAYER));
        copy(original, model);
        model.setAllVisible(true);
        model.hat.visible = false;
        return model;
    }

    @SuppressWarnings("unchecked")
    private static <T extends LivingEntity> void copy(HumanoidModel<T> from, HumanoidModel<?> to) {
        from.copyPropertiesTo((HumanoidModel<T>) to);
    }
}
