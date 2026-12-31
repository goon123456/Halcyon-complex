package com.halcyon.client;

import com.halcyon.Halcyon;
import com.halcyon.deco.Big;
import com.halcyon.deco.FanEntity;
import com.halcyon.deco.Prop;
import com.halcyon.deco.SlidingDoor;
import com.halcyon.deco.SlidingDoorEntity;
import com.halcyon.deco.Storage;
import com.halcyon.deco.StorageEntity;
import com.halcyon.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The parts that move: the leaves of sliding doors, and the doors, lids and drawers of what holds things. The rest is ordinary block models. */
final class DecoRenderers {
    private static final String[] PARTS = {"lab_door_l", "lab_door_r", "lab_door_l_glass", "lab_door_r_glass", "blast_door_l", "blast_door_r", "blast_door_lamp", "cell_door_l", "locker_door", "supply_crate_lid", "specimen_crate_lid", "filing_cabinet_drawer", "vent_fan_blades"};

    static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional e) -> {
            for (String part : PARTS) e.register(model(part));
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerBlockEntityRenderer(ModBlocks.SLIDING_DOOR.get(), c -> new Doors());
            e.registerBlockEntityRenderer(ModBlocks.STORAGE.get(), c -> new Lids());
            e.registerBlockEntityRenderer(ModBlocks.FAN.get(), c -> new Blades());
            e.registerBlockEntityRenderer(ModBlocks.NOTES.get(), c -> new Paper.OnWall());
            e.registerBlockEntityRenderer(ModBlocks.LIFT.get(), c -> new Depth(c.getFont()));
        });
    }

    private static ModelResourceLocation model(String part) {
        return ModelResourceLocation.standalone(Halcyon.id("block/" + part));
    }

    private static void draw(String part, BlockState state, PoseStack pose, MultiBufferSource buffers, RenderType type, int light) {
        Minecraft mc = Minecraft.getInstance();
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(type), state, mc.getModelManager().getModel(model(part)), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    /** Models face north. This turns them, about the middle of the first block. */
    private static void turn(PoseStack pose, Direction facing) {
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-0.5, 0, -0.5);
    }

    /** The brightest of some places: a leaf half inside a wall must not go black. */
    private static int brightest(BlockEntity entity, BlockPos... places) {
        int block = 0, sky = 0;
        for (BlockPos at : places) {
            int light = LevelRenderer.getLightColor(entity.getLevel(), at);
            block = Math.max(block, LightTexture.block(light));
            sky = Math.max(sky, LightTexture.sky(light));
        }
        return LightTexture.pack(block, sky);
    }

    private static final class Doors implements BlockEntityRenderer<SlidingDoorEntity> {
        @Override
        public void render(SlidingDoorEntity door, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
            BlockState state = door.getBlockState();
            if (!(state.getBlock() instanceof SlidingDoor block)) return;
            Direction facing = state.getValue(Big.FACING);
            BlockPos at = Big.step(door.getBlockPos(), facing, (block.kind.width - 1) / 2, block.kind.height / 2, 0);
            BlockPos beside = Big.step(at, facing, block.kind == SlidingDoor.Kind.LAB ? 1 : 0, 0, 0);
            int light = brightest(door, at, beside, at.relative(facing), at.relative(facing.getOpposite()));
            float t = door.open(partial);
            pose.pushPose();
            turn(pose, facing);
            switch (block.kind) {
                case LAB -> {
                    float gone = Mth.sin(t * Mth.HALF_PI) * 0.90f;
                    for (int side = -1; side <= 1; side += 2) leaf(side < 0 ? "lab_door_l" : "lab_door_r", side * gone, state, pose, buffers, light, true);
                }
                case BLAST -> { // it lets go with a jolt, then grinds
                    float s = Mth.clamp((PartingView.ajar(door, t, partial) - 0.10f) / 0.90f, 0, 1), gone = s * s * (3 - 2 * s) * 1.53f;
                    boolean moving = door.moving();
                    float shake = moving ? Mth.sin((door.getLevel().getGameTime() + partial) * 2.9f) * 0.004f : 0;
                    float bent = LiftRide.bent(door, partial); // something is beating on it from outside
                    pose.pushPose();
                    pose.translate(0, 0, -bent);
                    leaf("blast_door_l", -gone + shake, state, pose, buffers, light, false);
                    pose.translate(0, 0, bent * 0.35f);
                    leaf("blast_door_r", gone + shake, state, pose, buffers, light, false);
                    pose.popPose();
                    boolean flash = moving && (door.getLevel().getGameTime() / 5 & 1) == 0;
                    draw("blast_door_lamp", state, pose, buffers, Sheets.cutoutBlockSheet(), flash ? LightTexture.FULL_BRIGHT : dim(light));
                }
                case CELL -> leaf("cell_door_l", -(t * t * (3 - 2 * t)) * 0.92f, state, pose, buffers, light, false);
            }
            pose.popPose();
        }

        private static int dim(int light) {
            return LightTexture.pack(LightTexture.block(light) / 2, LightTexture.sky(light) / 2);
        }

        private static void leaf(String part, float x, BlockState state, PoseStack pose, MultiBufferSource buffers, int light, boolean glass) {
            pose.pushPose();
            pose.translate(x, 0, 0);
            draw(part, state, pose, buffers, Sheets.cutoutBlockSheet(), light);
            if (glass) draw(part + "_glass", state, pose, buffers, Sheets.translucentCullBlockSheet(), light);
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(SlidingDoorEntity door) {
            return AABB.ofSize(door.middle(), 7, 4, 7);
        }

        @Override
        public int getViewDistance() {
            return 128;
        }
    }

    private static final class Lids implements BlockEntityRenderer<StorageEntity> {
        @Override
        public void render(StorageEntity storage, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
            BlockState state = storage.getBlockState();
            if (!(state.getBlock() instanceof Storage block)) return;
            Direction facing = state.getValue(Prop.FACING);
            BlockPos at = storage.getBlockPos();
            float t = storage.open(partial);
            pose.pushPose();
            turn(pose, facing);
            switch (block.kind()) {
                case LOCKER -> hinge(pose, Axis.YP, -105 * t, 0.945f, 0, 0.09f);
                case SUPPLY_CRATE -> hinge(pose, Axis.XP, 85 * t, 0, 0.58f, 0.91f);
                case SPECIMEN_CRATE -> hinge(pose, Axis.XP, 85 * t, 0, 0.76f, 1);
                case FILING_CABINET -> pose.translate(0, 0, -0.55f * t);
            }
            String name = block.kind().name().toLowerCase(java.util.Locale.ROOT) + "_" + block.kind().part;
            int light = brightest(storage, at, at.above(), at.relative(facing));
            boolean within = HideView.within(storage);
            if (within) HideView.door(pose, buffers, light);
            else draw(name, state, pose, buffers, Sheets.cutoutBlockSheet(), light);
            float seen = block.kind() == Storage.Kind.LOCKER && !within ? storage.seen(partial) : 0;
            if (seen > 0) LodgerPeek.door(storage, seen, partial, pose, buffers, light);
            pose.popPose();
            if (seen > 0) LodgerPeek.rest(storage, seen, partial, pose, buffers, light);
        }

        private static void hinge(PoseStack pose, Axis axis, float degrees, float x, float y, float z) {
            pose.translate(x, y, z);
            pose.mulPose(axis.rotationDegrees(degrees));
            pose.translate(-x, -y, -z);
        }

        @Override
        public AABB getRenderBoundingBox(StorageEntity storage) {
            return new AABB(storage.getBlockPos()).inflate(1, 1.2, 1);
        }
    }

    private static final class Blades implements BlockEntityRenderer<FanEntity> {
        @Override
        public void render(FanEntity fan, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
            BlockState state = fan.getBlockState();
            Direction facing = state.getValue(Prop.FACING);
            BlockPos at = fan.getBlockPos();
            pose.pushPose();
            turn(pose, facing);
            pose.translate(0.5, 0.5, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(fan.degrees(partial)));
            pose.translate(-0.5, -0.5, 0);
            draw("vent_fan_blades", state, pose, buffers, Sheets.cutoutBlockSheet(), brightest(fan, at, at.relative(facing), at.relative(facing.getOpposite())));
            pose.popPose();
        }
    }

    /** Red figures in the window of a lift's panel: how many metres down it is. */
    private record Depth(net.minecraft.client.gui.Font font) implements BlockEntityRenderer<com.halcyon.lift.LiftPanelEntity> {
        @Override
        public void render(com.halcyon.lift.LiftPanelEntity panel, float partial, PoseStack pose, MultiBufferSource buffers, int packedLight, int overlay) {
            BlockState state = panel.getBlockState();
            String text = panel.text();
            if (text.isEmpty() || state.getValue(com.halcyon.deco.Fixture.FACE) != net.minecraft.world.level.block.state.properties.AttachFace.WALL) return;
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(com.halcyon.deco.Fixture.FACING).toYRot()));
            pose.translate(0, 0.245, -0.5 + 1.25 / 16);
            pose.scale(0.0125f, -0.0125f, 0.0125f);
            font.drawInBatch(text, -font.width(text) / 2f, -4, 0xFFFF3A22, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    private DecoRenderers() {}
}
