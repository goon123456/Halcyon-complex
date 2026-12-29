package com.halcyon.mixin;

import com.halcyon.client.LightShaders;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.Program;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets moving lights into the game's shaders. */
@Mixin(Program.class)
public class ProgramMixin {
    @ModifyExpressionValue(method = "compileShaderInternal", at = @At(value = "INVOKE", target = "Lorg/apache/commons/io/IOUtils;toString(Ljava/io/InputStream;Ljava/nio/charset/Charset;)Ljava/lang/String;"))
    private static String halcyon$lights(String source, @Local(argsOnly = true) Program.Type type, @Local(argsOnly = true, ordinal = 0) String name) {
        if (source == null) return null;
        return type == Program.Type.VERTEX ? LightShaders.vertex(source) : LightShaders.fragment(name, source);
    }
}
