package dev.freestylecompat;

import dev.freestylecompat.config.CompatConfig;

import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(FreestyleAndroidCompat.MOD_ID)
public final class FreestyleAndroidCompat {
    public static final String MOD_ID = "freestyle_android_compat";

    public FreestyleAndroidCompat() {
        ModLoadingContext.get().registerConfig(
            ModConfig.Type.CLIENT,
            CompatConfig.SPEC
        );
    }
}
