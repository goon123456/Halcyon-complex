package com.halcyon.client;

import java.lang.reflect.Method;
import net.neoforged.fml.ModList;

/** Asks Iris, if it is installed, whether a shader pack is running. */
public final class ShaderPacks {
    private static Object api;
    private static Method inUse;

    static {
        if (ModList.get().isLoaded("iris")) {
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = c.getMethod("getInstance").invoke(null);
                inUse = c.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException e) {
                api = null;
            }
        }
    }

    private ShaderPacks() {}

    public static boolean active() {
        if (api == null) return false;
        try {
            return (Boolean) inUse.invoke(api);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
