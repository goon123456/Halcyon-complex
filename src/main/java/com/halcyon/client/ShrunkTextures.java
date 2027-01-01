package com.halcyon.client;

import com.halcyon.Halcyon;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Optional;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Most creature textures are in the jar as .hpx, a fifth of the size (see {@link Packed}). {@link HdTexture} reads those itself. The game's own
 * drawing and shader packs ask for the .png, and this hidden pack makes it for them when they do.
 */
final class ShrunkTextures extends AbstractPackResources {
    private static final String FOLDER = "textures/entity/";

    private ShrunkTextures(PackLocationInfo location) {
        super(location);
    }

    static void onPacks(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        PackLocationInfo info = new PackLocationInfo("mod/" + Halcyon.MODID + ":textures", Component.literal(Halcyon.MODID), PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier open = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo location) { return new ShrunkTextures(location); }
            @Override public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { return new ShrunkTextures(location); }
        };
        Pack.Metadata meta = new Pack.Metadata(Component.empty(), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), java.util.List.of(), true);
        event.addRepositorySource(packs -> packs.accept(new Pack(info, open, meta, new PackSelectionConfig(true, Pack.Position.BOTTOM, false))));
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation at) {
        String path = at.getPath();
        if (type != PackType.CLIENT_RESOURCES || !at.getNamespace().equals(Halcyon.MODID) || !path.startsWith(FOLDER) || !path.endsWith(".png") || path.endsWith(".alpha.png")) return null;
        if (!Files.exists(ModList.get().getModFileById(Halcyon.MODID).getFile().findResource("assets", Halcyon.MODID, path.substring(0, path.length() - 4) + ".hpx"))) return null;
        return () -> {
            try {
                return new ByteArrayInputStream(HdTexture.png(Minecraft.getInstance().getResourceManager(), at));
            } catch (java.util.concurrent.CompletionException e) {
                throw new IOException(e.getCause());
            }
        };
    }

    /** Rows of RGBA, each after a zero, as the quickest kind of PNG there is: nobody keeps it. */
    static byte[] png(int width, int height, byte[] rows) {
        try {
            ByteArrayOutputStream packed = new ByteArrayOutputStream(rows.length + rows.length / 1000 + 100);
            Deflater none = new Deflater(Deflater.NO_COMPRESSION);
            try (DeflaterOutputStream out = new DeflaterOutputStream(packed, none, 1 << 16)) {
                out.write(rows);
            }
            none.end();
            ByteArrayOutputStream all = new ByteArrayOutputStream(packed.size() + 100);
            DataOutputStream out = new DataOutputStream(all);
            out.writeLong(0x89504E470D0A1A0AL);
            chunk(out, "IHDR", java.nio.ByteBuffer.allocate(13).putInt(width).putInt(height).put(new byte[] {8, 6, 0, 0, 0}).array());
            chunk(out, "IDAT", packed.toByteArray());
            chunk(out, "IEND", new byte[0]);
            return all.toByteArray();
        } catch (IOException e) {
            throw new AssertionError(e); // it only goes into memory
        }
    }

    private static void chunk(DataOutputStream out, String name, byte[] data) throws IOException {
        byte[] id = name.getBytes(StandardCharsets.US_ASCII);
        CRC32 sum = new CRC32();
        sum.update(id);
        sum.update(data);
        out.writeInt(data.length);
        out.write(id);
        out.write(data);
        out.writeInt((int) sum.getValue());
    }

    @Nullable @Override public IoSupplier<InputStream> getRootResource(String... elements) { return null; }
    @Override public void listResources(PackType type, String namespace, String path, ResourceOutput output) {}
    @Override public Set<String> getNamespaces(PackType type) { return type == PackType.CLIENT_RESOURCES ? Set.of(Halcyon.MODID) : Set.of(); }
    @Override public void close() {}
}
