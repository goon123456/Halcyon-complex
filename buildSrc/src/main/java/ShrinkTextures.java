import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.w3c.dom.NodeList;

/**
 * Creature textures for the jar, a third of their size and with all their pixels. The .png files in the repository stay as
 * they are, and nobody has to do anything for a new one.
 *
 * <p>Two things make them smaller. What no triangle of the creature's own mesh touches is filled with a smooth blend of what
 * is round it: it is never seen, and took up half of the file. The rest becomes a .jpg of high quality with full colour
 * resolution, and what is see-through or glows goes beside it unchanged, as a grey .alpha.png.
 * com.halcyon.client.HdTexture and ShrunkTextures read them.
 */
@CacheableTask
public abstract class ShrinkTextures extends DefaultTask {
    /** Change this when the result changes, so that it is all made again. */
    private static final String VERSION = "1";
    private static final float COLOUR = 0.90f, MAPS = 0.85f;
    private static final int SMALLEST = 512, MARGIN = 4;

    @InputDirectory @PathSensitive(PathSensitivity.RELATIVE) public abstract DirectoryProperty getTextures();
    @InputDirectory @PathSensitive(PathSensitivity.RELATIVE) public abstract DirectoryProperty getMeshes();
    /** The files, in assets/halcyon/textures/entity. */
    @OutputDirectory public abstract DirectoryProperty getInto();

    @TaskAction
    public void shrink() throws Exception {
        System.setProperty("java.awt.headless", "true");
        ImageIO.setUseCache(false);
        File from = getTextures().get().getAsFile(), root = getInto().get().getAsFile(), to = new File(root, "assets/halcyon/textures/entity"), list = new File(getTemporaryDir(), "made.txt");
        Files.createDirectories(to.toPath());
        Map<String, String> before = new TreeMap<>(), after = new java.util.concurrent.ConcurrentSkipListMap<>();
        if (list.exists()) for (String line : Files.readAllLines(list.toPath())) before.put(line.substring(65), line.substring(0, 64));
        Set<String> made = java.util.concurrent.ConcurrentHashMap.newKeySet();
        ExecutorService workers = Executors.newFixedThreadPool(Math.min(4, Runtime.getRuntime().availableProcessors()));
        List<Future<?>> all = new ArrayList<>();
        for (File file : from.listFiles()) all.add(workers.submit(() -> {
            String stem = file.getName().replaceAll("(_[nse])?\\.png$", "");
            List<File> meshes = new ArrayList<>();
            for (String far : new String[] {"", "_far"}) {
                File mesh = new File(getMeshes().get().getAsFile(), stem + far + ".hmdl");
                if (mesh.exists()) meshes.add(mesh);
            }
            MessageDigest sum = MessageDigest.getInstance("SHA-256");
            sum.update((VERSION + COLOUR + MAPS + MARGIN).getBytes(StandardCharsets.UTF_8));
            sum.update(Files.readAllBytes(file.toPath()));
            for (File mesh : meshes) sum.update(Files.readAllBytes(mesh.toPath()));
            String key = HexFormat.of().formatHex(sum.digest()), name = file.getName().replaceAll("\\.png$", "");
            File small = new File(to, name + ".jpg"), alpha = new File(to, name + ".alpha.png"), same = new File(to, file.getName());
            after.put(file.getName(), key);
            if (!key.equals(before.get(file.getName())) || !small.exists() && !same.exists()) {
                for (File old : new File[] {small, alpha, same}) Files.deleteIfExists(old.toPath());
                if (!file.getName().endsWith(".png") || !one(file, meshes, name.endsWith("_n") || name.endsWith("_s") ? MAPS : COLOUR, small, alpha)) Files.copy(file.toPath(), same.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            for (File is : new File[] {small, alpha, same}) if (is.exists()) made.add(is.getName());
            return null;
        }));
        workers.shutdown();
        for (Future<?> f : all) f.get();
        for (File old : to.listFiles()) if (!made.contains(old.getName())) Files.delete(old.toPath()); // its .png is gone
        StringBuilder text = new StringBuilder();
        after.forEach((name, key) -> text.append(key).append(' ').append(name).append('\n'));
        Files.writeString(list.toPath(), text);
        long was = 0, is = 0;
        for (File f : from.listFiles()) was += f.length();
        for (File f : to.listFiles()) is += f.length();
        getLogger().lifecycle("Creature textures: {} MB made into {} MB", was / 1000000, is / 1000000);
    }

    /** Whether it was worth it. */
    private static boolean one(File file, List<File> meshes, float quality, File small, File alpha) throws IOException {
        BufferedImage read = ImageIO.read(file);
        int w = read.getWidth(), h = read.getHeight(), n = w * h;
        if (w < SMALLEST) return false;
        int[] argb = read.getRGB(0, 0, w, h, null, 0, w);
        boolean solid = true;
        for (int i = 0; i < n && solid; i++) solid = argb[i] >>> 24 == 255;
        if (!meshes.isEmpty() && w == h && Integer.bitCount(w / 3 * 3 == w ? w / 3 : w) == 1) smooth(argb, w, touched(meshes, w));
        BufferedImage rgb = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] out = ((DataBufferInt) rgb.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < n; i++) out[i] = argb[i] & 0xFFFFFF;
        byte[] jpg = jpg(rgb, quality), png = new byte[0];
        if (!solid) {
            BufferedImage grey = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
            byte[] a = ((DataBufferByte) grey.getRaster().getDataBuffer()).getData();
            for (int i = 0; i < n; i++) a[i] = (byte) (argb[i] >>> 24);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            ImageIO.write(grey, "png", o);
            png = o.toByteArray();
        }
        if (jpg.length + png.length > file.length() * 0.85) return false;
        Files.write(small.toPath(), jpg);
        if (!solid) Files.write(alpha.toPath(), png);
        return true;
    }

    /** With as many pixels for the colours as for the brightness, which the writer does not do unless it is told. */
    private static byte[] jpg(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            IIOMetadata meta = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), param);
            String format = meta.getNativeMetadataFormatName();
            IIOMetadataNode tree = (IIOMetadataNode) meta.getAsTree(format);
            NodeList parts = tree.getElementsByTagName("componentSpec");
            for (int i = 0; i < parts.getLength(); i++) {
                ((IIOMetadataNode) parts.item(i)).setAttribute("HsamplingFactor", "1");
                ((IIOMetadataNode) parts.item(i)).setAttribute("VsamplingFactor", "1");
            }
            meta.setFromTree(format, tree);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (var stream = ImageIO.createImageOutputStream(out)) {
                writer.setOutput(stream);
                writer.write(null, new IIOImage(image, null, meta), param);
            }
            return out.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    // ------------------------------------------------------------------ what is never seen

    /** Which pixels some triangle uses, and a few more round them for the smaller versions the graphics card makes. */
    private static boolean[] touched(List<File> meshes, int size) throws IOException {
        BufferedImage map = new BufferedImage(size, size, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = map.createGraphics();
        g.setColor(Color.WHITE);
        for (File mesh : meshes) {
            ByteBuffer in = ByteBuffer.wrap(Files.readAllBytes(mesh.toPath())).order(ByteOrder.LITTLE_ENDIAN);
            in.getInt();
            for (int bones = in.getInt(); bones > 0; bones--) {
                skipName(in);
                in.position(in.position() + 14);
            }
            int count = in.getInt();
            float[] uv = new float[count * 2];
            for (int i = 0; i < count; i++) {
                in.position(in.position() + 24);
                uv[i * 2] = in.getFloat() * size;
                uv[i * 2 + 1] = in.getFloat() * size;
                in.position(in.position() + 8);
            }
            for (int groups = in.getInt(); groups > 0; groups--) {
                skipName(in);
                for (int triangles = in.getInt(); triangles > 0; triangles--) {
                    Polygon p = new Polygon();
                    for (int k = 0; k < 3; k++) {
                        int v = in.getInt();
                        p.addPoint((int) Math.floor(uv[v * 2]), (int) Math.floor(uv[v * 2 + 1]));
                    }
                    g.fillPolygon(p);
                    g.drawPolygon(p);
                }
            }
        }
        g.dispose();
        byte[] on = ((DataBufferByte) map.getRaster().getDataBuffer()).getData();
        boolean[] across = new boolean[size * size], wide = new boolean[size * size];
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) if (on[y * size + x] != 0)
            for (int k = Math.max(0, x - MARGIN); k <= Math.min(size - 1, x + MARGIN); k++) across[y * size + k] = true;
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) if (across[y * size + x])
            for (int k = Math.max(0, y - MARGIN); k <= Math.min(size - 1, y + MARGIN); k++) wide[k * size + x] = true;
        return wide;
    }

    private static void skipName(ByteBuffer in) {
        in.position(in.position() + 2 + in.getShort(in.position()));
    }

    /** Makes the picture smaller and smaller out of what is used, and fills the gaps from there. */
    private static void smooth(int[] argb, int size, boolean[] used) {
        int[] tones = new int[size * size];
        for (int shift = 0; shift <= 16; shift += 8) {
            float[] sum = new float[size * size], weight = new float[size * size];
            for (int i = 0; i < sum.length; i++) if (used[i]) {
                sum[i] = argb[i] >> shift & 255;
                weight[i] = 1;
            }
            float[] full = fill(sum, weight, size);
            for (int i = 0; i < full.length; i++) tones[i] |= (used[i] ? argb[i] >> shift & 255 : Math.clamp(Math.round(full[i]), 0, 255)) << shift;
        }
        for (int i = 0; i < argb.length; i++) argb[i] = argb[i] & 0xFF000000 | tones[i];
    }

    private static float[] fill(float[] sum, float[] weight, int size) {
        float[] value = new float[size * size];
        if (size % 2 == 0) {
            int half = size / 2;
            float[] s = new float[half * half], w = new float[half * half];
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                s[y / 2 * half + x / 2] += sum[y * size + x];
                w[y / 2 * half + x / 2] += weight[y * size + x];
            }
            float[] less = fill(s, w, half);
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                float u = (x - 0.5f) / 2, v = (y - 0.5f) / 2;
                int x0 = (int) Math.floor(u), y0 = (int) Math.floor(v), x1 = Math.min(half - 1, x0 + 1), y1 = Math.min(half - 1, y0 + 1);
                float fx = u - x0, fy = v - y0;
                x0 = Math.max(0, x0);
                y0 = Math.max(0, y0);
                value[y * size + x] = (less[y0 * half + x0] * (1 - fx) + less[y0 * half + x1] * fx) * (1 - fy) + (less[y1 * half + x0] * (1 - fx) + less[y1 * half + x1] * fx) * fy;
            }
        } else {
            float s = 0, w = 0;
            for (int i = 0; i < sum.length; i++) { s += sum[i]; w += weight[i]; }
            java.util.Arrays.fill(value, w == 0 ? 0 : s / w);
        }
        for (int i = 0; i < value.length; i++) if (weight[i] > 0) value[i] = sum[i] / weight[i];
        return value;
    }
}
