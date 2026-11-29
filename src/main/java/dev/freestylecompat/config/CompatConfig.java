package dev.freestylecompat.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class CompatConfig {
    private static final ForgeConfigSpec.Builder BUILDER =
        new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.DoubleValue MIC_GAIN_DB;

    public static final ForgeConfigSpec SPEC;

    static {
        BUILDER.push("microphone");

        MIC_GAIN_DB = BUILDER
            .comment("Microphone gain in decibels. Range: 0 to 20.")
            .defineInRange("gainDb", 0.0, 0.0, 20.0);

        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private CompatConfig() {
    }
}
