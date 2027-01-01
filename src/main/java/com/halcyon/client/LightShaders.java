package com.halcyon.client;

import com.halcyon.Halcyon;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Teaches the game's own shaders about {@link Lights}, and Sodium's, by changing their text on the way to the graphics card. */
public final class LightShaders {
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{");
    private static final Pattern VERSION = Pattern.compile("#version[^\\n]*\\n");
    private static final String FOGGED = "fragColor = linear_fog(color,", SODIUM_LIT = "v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);";
    private static final Pattern SODIUM_READ = Pattern.compile("vec4 (\\w+) = texture\\(u_BlockTex, [^;]+;");
    private static final String IMPORT = "#moj_import <halcyon:lights.glsl>";
    private static boolean sodiumReady;
    /** What stands in the world and has a texture of its own. Text, shadows, clouds and beams are left alone. */
    private static final Set<String> LIT = Set.of("rendertype_solid", "rendertype_cutout", "rendertype_cutout_mipped", "rendertype_translucent", "rendertype_tripwire",
            "rendertype_entity_solid", "rendertype_entity_cutout", "rendertype_entity_cutout_no_cull", "rendertype_entity_cutout_no_cull_z_offset", "rendertype_entity_smooth_cutout",
            "rendertype_entity_translucent", "rendertype_entity_translucent_cull", "rendertype_entity_no_outline", "rendertype_entity_decal", "rendertype_item_entity_translucent_cull", "rendertype_armor_cutout_no_cull", "particle");

    private LightShaders() {}

    /** Every vertex shader hands on the colour from before the light and the way it faces, because any of them may go with a shader below. */
    public static String vertex(String source) {
        Matcher main = MAIN.matcher(source);
        if (!main.find()) return source;
        // At the end of it: Sable, for its flying ships, puts something of its own after the first line and needs what that line says.
        int end = main.end();
        for (int open = 1; end < source.length() && (open += switch (source.charAt(end)) { case '{' -> 1; case '}' -> -1; default -> 0; }) > 0; ) end++;
        if (end == source.length()) return source;
        return source.substring(0, main.start()) + "out vec4 halcyonTint;\nout vec3 halcyonNormal;\n" + source.substring(main.start(), end)
                + "\n    halcyonTint = " + (source.contains("in vec4 Color;") ? "Color" : "vec4(1.0)") + ";\n    halcyonNormal = " + (source.contains("in vec3 Normal;") ? "Normal" : "vec3(0.0)") + ";\n" + source.substring(end);
    }

    public static String fragment(String name, String source) {
        if (!LIT.contains(name.startsWith("minecraft:") ? name.substring(10) : name) || !source.contains(FOGGED) || !source.contains("texture(Sampler0, texCoord0)")) return source;
        String colour = "texture(Sampler0, texCoord0).rgb * halcyonTint.rgb * ColorModulator.rgb";
        if (source.contains("in vec4 overlayColor;")) colour = "mix(overlayColor.rgb, " + colour + ", overlayColor.a)";
        return declare(source, IMPORT + "\nin vec4 halcyonTint;\nin vec3 halcyonNormal;\n")
                .replace(FOGGED, "color.rgb = halcyon_lit(color.rgb, " + colour + ", halcyonNormal);\n    " + FOGGED);
    }

    /** One of the game's shaders, read from its file with everything it imports already in it. */
    public static String again(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation file, @javax.annotation.Nullable String source) {
        if (source == null || file == null || source.contains("halcyonTint")) return source;
        String path = file.getPath();
        if (path.endsWith(".vsh")) return vertex(source);
        String lit = fragment(path.substring(path.lastIndexOf('/') + 1).replace(".fsh", ""), source);
        try {
            return lit.contains(IMPORT) ? lit.replace(IMPORT, lights()) : lit;
        } catch (IOException e) {
            return source;
        }
    }

    private static String lights() throws IOException {
        try (InputStream in = LightShaders.class.getResourceAsStream("/assets/" + Halcyon.MODID + "/shaders/include/lights.glsl")) {
            if (in == null) throw new IOException("no lights.glsl");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Works on Sodium 0.6 and 0.8, which name things differently. The two halves are only changed together, or they would not fit. */
    public static String sodium(String path, String source) {
        if (path.equals("blocks/block_layer_opaque.vsh")) {
            sodiumReady = source.contains(SODIUM_LIT);
            return sodiumReady ? declare(source, "out vec4 halcyonTint;\n").replace(SODIUM_LIT, SODIUM_LIT + "\n    halcyonTint = _vert_color;") : source;
        }
        if (!sodiumReady || !path.equals("blocks/block_layer_opaque.fsh")) return source;
        Matcher read = SODIUM_READ.matcher(source);
        if (!read.find() || !source.contains("fragColor = _linearFog(" + read.group(1) + ",")) return source;
        String colour = read.group(1), fogged = "fragColor = _linearFog(" + colour + ",";
        try {
            // It does not say which way a block faces, but the shape of the surface on the screen does.
            return declare(source, lights() + "in vec4 halcyonTint;\nvec3 halcyon_facing() {\n    vec4 p = halcyonBack * vec4(vec3(gl_FragCoord.xy / halcyonView.xy, gl_FragCoord.z) * 2.0 - 1.0, 1.0);\n    vec3 pos = p.xyz / p.w;\n    return normalize(cross(dFdx(pos), dFdy(pos)));\n}\n")
                    .replace(read.group(), read.group() + "\n    vec3 halcyonColour = " + colour + ".rgb * halcyonTint.rgb, halcyonNormal = halcyon_facing();")
                    .replace(fogged, colour + ".rgb = halcyon_lit(" + colour + ".rgb, halcyonColour, halcyonNormal);\n    " + fogged);
        } catch (IOException e) {
            return source;
        }
    }

    private static String declare(String source, String what) {
        Matcher version = VERSION.matcher(source);
        return version.find() ? source.substring(0, version.end()) + what + source.substring(version.end()) : source;
    }
}
