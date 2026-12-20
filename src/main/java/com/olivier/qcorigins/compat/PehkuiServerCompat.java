package com.olivier.qcorigins.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import virtuoel.pehkui.api.ScaleTypes;

public class PehkuiServerCompat {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("pehkui");

    /** Échelle de mouvement effective de l'entité, 1.0 sans Pehkui. */
    public static float motionScale(Entity e) {
        if (!LOADED) return 1f;
        return Impl.motionScale(e);
    }

    public static float entityScale(Entity e) {
        if (!LOADED) return 1f;
        return Impl.entityScale(e);
    }

    private static final class Impl {
        static float motionScale(Entity e) {
            return ScaleTypes.MOTION.getScaleData(e).getScale();
        }

        static float entityScale(Entity e) {
            float base = ScaleTypes.BASE.getScaleData(e).getScale();
            float height = ScaleTypes.HEIGHT.getScaleData(e).getScale();
            return base * height;
        }
    }
}
