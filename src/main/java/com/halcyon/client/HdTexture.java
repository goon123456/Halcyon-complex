package com.halcyon.client;

import com.halcyon.Halcyon;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * A large texture with smooth filtering and mipmaps, which the game does not give entity textures.
 *
 * <p>Registering one costs nothing. It is read off the render thread as soon as something that wears it comes near
 * ({@link #expect}), or at the latest when it is drawn, and it leaves the graphics card again when nothing has drawn it for a
 * while: all of them at once would take some gigabytes there.
 */
public final class HdTexture extends AbstractTexture {
    /** How long one stays after it was last drawn, and how often to look. */
    private static final long KEEP = 120_000;
    private static final int LOOK = 100;

    private static final Map<ResourceLocation, HdTexture> ALL = new HashMap<>();

    private final ResourceLocation file;
    @Nullable private ResourceManager resources;
    @Nullable private CompletableFuture<Picture> reading;
    private boolean there, busy;
    private long used;

    private HdTexture(ResourceLocation file) {
        this.file = file;
    }

    public static void register(ResourceLocation name, ResourceLocation file) {
        HdTexture texture = new HdTexture(file);
        ALL.put(file, texture);
        texture.busy = true; // Veil, which comes with Create Aeronautics, asks for the number of each right here to write a name on it: that is not drawing it
        Minecraft.getInstance().getTextureManager().register(name, texture);
        texture.busy = false;
    }

    // ------------------------------------------------------------------ when it is there

    /** Called when it is registered and when the resources change: whatever was there is no longer right. */
    @Override
    public void load(ResourceManager resources) {
        this.resources = resources;
        forget();
        super.releaseId();
    }

    private void forget() {
        there = false;
        if (reading != null) reading.thenAccept(Picture::free);
        reading = null;
    }

    @Override
    public void releaseId() {
        forget();
        super.releaseId();
    }

    /** Whoever draws with it asks for this first. */
    @Override
    public int getId() {
        if (!busy) {
            used = Util.getMillis();
            if (!there) {
                siblings();
                upload();
            }
        }
        return super.getId();
    }

    private void read() {
        if (there || reading != null || resources == null) return;
        ResourceManager from = resources;
        used = Util.getMillis();
        long asked = Util.getMillis();
        reading = CompletableFuture.supplyAsync(() -> {
            long begun = Util.getMillis();
            Picture p = Picture.read(from, file);
            if (Halcyon.CHECKING) Halcyon.LOGGER.info("CHECK texture {} {}x{} read in {} ms, there after {}", file.getPath(), p.width, p.height, Util.getMillis() - begun, Util.getMillis() - asked);
            return p;
        }, Util.backgroundExecutor());
    }

    /** The colour, the relief and the shine are always wanted together, so they are read at the same time. */
    private void siblings() {
        String path = file.getPath().replaceAll("(_[nse])?\\.png$", "");
        for (String map : new String[] {"", "_n", "_s"}) {
            HdTexture other = ALL.get(file.withPath(path + map + ".png"));
            if (other != null) other.read();
        }
        read();
    }

    private void upload() {
        there = true; // also if it goes wrong: once is enough
        if (reading == null) return;
        Picture p;
        try {
            p = reading.join();
        } catch (CompletionException e) {
            Halcyon.LOGGER.error("Could not read {}", file, e.getCause());
            p = Picture.blank();
        }
        reading = null;
        busy = true;
        try {
            TextureUtil.prepareImage(getId(), Math.max(0, Mth.log2(p.width) - 3), p.width, p.height);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager._texSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, p.width, p.height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MemoryUtil.memAddress(p.pixels));
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            setFilter(true, true);
        } finally {
            busy = false;
            p.free();
        }
    }

    /** The game resets filtering to blocky before each draw; keep it smooth. */
    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(true, true);
    }

    // ------------------------------------------------------------------ before it is needed, and after

    /** Something came near: what it wears is read while it is still too far off to be seen. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() || !event.getEntity().getType().builtInRegistryHolder().key().location().getNamespace().equals(Halcyon.MODID)) return;
        Minecraft mc = Minecraft.getInstance();
        Entity entity = event.getEntity();
        mc.execute(() -> {
            if (entity.isRemoved()) return;
            ResourceLocation texture = mc.getEntityRenderDispatcher().getRenderer(entity).getTextureLocation(entity);
            if (ShaderPacks.active()) ahead(mc, texture);
            else expect(texture);
        });
    }

    /** Reads what belongs to that texture, if it is one of these: also the wings, the belly and so on, which begin with the same name. */
    private static void expect(@Nullable ResourceLocation texture) {
        if (texture == null || !ALL.containsKey(texture)) return;
        String name = texture.getPath().replaceAll("(_body|_young)?\\.png$", "");
        ALL.forEach((file, t) -> {
            if (file.getNamespace().equals(texture.getNamespace()) && (file.getPath().equals(name + ".png") || file.getPath().startsWith(name + "_") || file.getPath().endsWith("/blood.png"))) t.read();
        });
    }

    /** With a shader pack the game asks for the .png files in the middle of drawing, once. Unpacked by then, they do not stop it. */
    private static final Map<ResourceLocation, CompletableFuture<byte[]>> AHEAD = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<ResourceLocation> ASKED = new java.util.HashSet<>();

    private static void ahead(Minecraft mc, @Nullable ResourceLocation texture) {
        if (texture == null || !texture.getNamespace().equals(Halcyon.MODID) || !ASKED.add(texture)) return;
        for (String map : new String[] {"", "_n", "_s"}) {
            ResourceLocation file = texture.withPath(p -> p.replaceAll("\\.png$", map + ".png"));
            if (mc.getResourceManager().getResource(file.withPath(p -> p.replaceAll("\\.png$", ".hpx"))).isEmpty()) continue;
            AHEAD.put(file, CompletableFuture.supplyAsync(() -> unpacked(mc.getResourceManager(), file), Util.backgroundExecutor()));
            CompletableFuture.delayedExecutor(KEEP, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> AHEAD.remove(file)); // nobody came for it
        }
    }

    /** For blocks, which nobody announces: whether its colour, relief and shine are there. If not they are fetched, and it is drawn a moment later. */
    static boolean ready(ResourceLocation file) {
        HdTexture color = ALL.get(file);
        if (color == null || ShaderPacks.active()) return true;
        String path = file.getPath().replaceAll("\\.png$", "");
        boolean all = true;
        for (String map : new String[] {"", "_n", "_s"}) {
            HdTexture t = ALL.get(file.withPath(path + map + ".png"));
            if (t != null && !t.there) all = false;
        }
        if (!all) color.siblings();
        return all;
    }

    public static void onTick(ClientTickEvent.Post event) {
        long now = Util.getMillis();
        boolean look = Minecraft.getInstance().player != null && Minecraft.getInstance().player.tickCount % LOOK == 0;
        boolean one = false;
        for (HdTexture t : ALL.values()) {
            if (!t.there && !one && t.reading != null && t.reading.isDone()) { // one a tick, so that none of them is felt
                t.upload();
                one = true;
            }
            if (look && t.there && now - t.used > KEEP) t.releaseId();
        }
    }

    /** For checks: where the untouched ones are, to look at them beside those of the build. */
    @Nullable private static java.nio.file.Path originals;

    static void originals(@Nullable String folder) {
        originals = folder == null ? null : java.nio.file.Path.of(folder);
        ALL.values().forEach(HdTexture::releaseId);
    }

    /** For checks: how many are on the graphics card, and how many megabytes that is. */
    static String report() {
        List<String> on = new ArrayList<>();
        ALL.values().forEach(t -> { if (t.there) on.add(t.file.getPath().replaceAll(".*/|\\.png", "")); });
        return on.size() + " of " + ALL.size() + " " + on;
    }

    // ------------------------------------------------------------------ the files

    /** Its pixels, outside of Java's memory. */
    private static final class Picture {
        final int width, height;
        final ByteBuffer pixels;
        private final boolean stb;

        private Picture(int width, int height, ByteBuffer pixels, boolean stb) {
            this.width = width;
            this.height = height;
            this.pixels = pixels;
            this.stb = stb;
        }

        static Picture blank() {
            return new Picture(1, 1, MemoryUtil.memAlloc(4).putInt(0, 0xFF808080), false);
        }

        /** The build puts most of them into the jar as an .hpx, with a .alpha.png beside it if they are not solid (buildSrc/ShrinkTextures). */
        static Picture read(ResourceManager resources, ResourceLocation file) {
            try {
                if (originals != null) return decode(java.nio.file.Files.readAllBytes(originals.resolve(file.getPath())), 4);
                Optional<Resource> small = resources.getResource(file.withPath(p -> p.replaceAll("\\.png$", ".hpx")));
                if (small.isEmpty()) return decode(resources.getResourceOrThrow(file), 4);
                Picture p = packed(small.get());
                Optional<Resource> alpha = resources.getResource(file.withPath(n -> n.replaceAll("\\.png$", ".alpha.png")));
                if (alpha.isPresent()) {
                    Picture a = null;
                    try {
                        a = decode(alpha.get(), 1);
                        if (a.width != p.width || a.height != p.height) throw new IOException("sizes differ");
                        long to = MemoryUtil.memAddress(p.pixels) + 3, from = MemoryUtil.memAddress(a.pixels);
                        for (int i = 0, n = p.width * p.height; i < n; i++) MemoryUtil.memPutByte(to + 4L * i, MemoryUtil.memGetByte(from + i));
                    } catch (IOException e) {
                        p.free();
                        throw e;
                    } finally {
                        if (a != null) a.free();
                    }
                }
                return p;
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }

        private static Picture packed(Resource resource) throws IOException {
            try (InputStream in = resource.open()) {
                Packed.Size size = new Packed.Size();
                byte[] rgba = Packed.unpack(in.readAllBytes(), size);
                return new Picture(size.width, size.height, MemoryUtil.memAlloc(rgba.length).put(rgba).flip(), false);
            } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                throw new IOException(e);
            }
        }

        private static Picture decode(Resource resource, int channels) throws IOException {
            try (InputStream in = resource.open()) {
                return decode(in.readAllBytes(), channels);
            }
        }

        private static Picture decode(byte[] bytes, int channels) throws IOException {
            ByteBuffer raw = MemoryUtil.memAlloc(bytes.length);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                raw.put(bytes).flip();
                var w = stack.mallocInt(1);
                var h = stack.mallocInt(1);
                ByteBuffer pixels = STBImage.stbi_load_from_memory(raw, w, h, stack.mallocInt(1), channels);
                if (pixels == null) throw new IOException(STBImage.stbi_failure_reason());
                return new Picture(w.get(0), h.get(0), pixels, true);
            } finally {
                MemoryUtil.memFree(raw);
            }
        }

        void free() {
            if (stb) STBImage.stbi_image_free(pixels);
            else MemoryUtil.memFree(pixels);
        }
    }

    /** One of them as the .png it was made from, for those who ask for it by that name: the game's own drawing, and shader packs. */
    static byte[] png(ResourceManager resources, ResourceLocation file) {
        CompletableFuture<byte[]> ready = AHEAD.remove(file);
        return ready != null ? ready.join() : unpacked(resources, file);
    }

    private static byte[] unpacked(ResourceManager resources, ResourceLocation file) {
        Picture p = Picture.read(resources, file);
        try {
            byte[] rows = new byte[p.height * (p.width * 4 + 1)];
            for (int y = 0; y < p.height; y++) p.pixels.get(y * p.width * 4, rows, y * (p.width * 4 + 1) + 1, p.width * 4);
            return ShrunkTextures.png(p.width, p.height, rows);
        } finally {
            p.free();
        }
    }
}
