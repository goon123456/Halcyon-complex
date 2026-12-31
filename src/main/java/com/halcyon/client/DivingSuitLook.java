package com.halcyon.client;

import com.halcyon.Halcyon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** The diving suit as it is worn: it is one item where a chestplate goes, but it covers head, arms and legs too. The helmet and the set on the back are drawn by DivingGear. */
public final class DivingSuitLook implements IClientItemExtensions {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Halcyon.id("diving_suit"), "main");
    private HumanoidModel<LivingEntity> model;

    public static LayerDefinition layer() {
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(0.42f), 0);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public Model getGenericArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        // only the layer on a whole body gets the whole suit. Anything else asking is after one piece of it, such as the sleeve that
        // PackEngine puts on your own arm in first person: given the whole suit, trunk and legs were drawn there too, across the view
        if (original.getClass() != net.minecraft.client.model.HumanoidArmorModel.class) return original;
        if (model == null) model = new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(LAYER));
        copy(original, model);
        model.setAllVisible(true);
        model.hat.visible = false;
        model.head.visible = false; // the helmet is a shape of its own, and this box would stick out of it
        return model;
    }

    @SuppressWarnings("unchecked")
    private static <T extends LivingEntity> void copy(HumanoidModel<T> from, HumanoidModel<?> to) {
        from.copyPropertiesTo((HumanoidModel<T>) to);
    }
}
