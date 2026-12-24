package com.marcsanz.dev.solsticevigil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Opciones. Las del servidor se copian al empezar cada Vigil, así que un cambio nunca altera una en marcha. */
public final class Config {
    private static final ModConfigSpec.Builder SERVER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.DoubleValue DURATION = SERVER.comment("Length of the three night phases")
        .translation("config.solsticevigil.duration").defineInRange("duration", 1.0, 0.5, 2.0);
    private static final ModConfigSpec.DoubleValue HEAT_LOSS = SERVER.comment("How fast Vigil Braziers lose heat")
        .translation("config.solsticevigil.heat_loss").defineInRange("heat_loss", 1.0, 0.5, 2.0);
    private static final ModConfigSpec.DoubleValue CREATURES = SERVER.comment("Maximum creatures alive at once")
        .translation("config.solsticevigil.creatures").defineInRange("creatures", 1.0, 0.5, 2.0);
    private static final ModConfigSpec.BooleanValue BOSS = SERVER.comment("Whether Old Mother Rime comes")
        .translation("config.solsticevigil.boss").define("boss", true);
    private static final ModConfigSpec.IntValue DISTANCE = SERVER.comment("Minimum blocks between two Vigils")
        .translation("config.solsticevigil.distance").defineInRange("distance", (int) Balance.MIN_VIGIL_DISTANCE, 64, 1000);
    private static final ModConfigSpec.ConfigValue<List<? extends String>> DIMENSIONS = SERVER.comment("Dimensions where a Vigil can be kept")
        .translation("config.solsticevigil.dimensions")
        .defineListAllowEmpty("dimensions", List.of("minecraft:overworld"), () -> "minecraft:overworld", value -> value instanceof String);
    public static final ModConfigSpec SERVER_SPEC = SERVER.build();

    private static final ModConfigSpec.Builder CLIENT = new ModConfigSpec.Builder();
    private static final ModConfigSpec.IntValue FOG = CLIENT.comment("Fog strength during a Vigil, in percent")
        .translation("config.solsticevigil.fog").defineInRange("fog", 100, 0, 100);
    private static final ModConfigSpec.BooleanValue REDUCED_PARTICLES = CLIENT.comment("Fewer weather particles during a Vigil")
        .translation("config.solsticevigil.reduced_particles").define("reduced_particles", false);
    private static final ModConfigSpec.BooleanValue SHOW_BAR = CLIENT.comment("Show the Vigil bar")
        .translation("config.solsticevigil.show_bar").define("show_bar", true);
    private static final ModConfigSpec.BooleanValue CAMP_BY_DEFAULT = CLIENT.comment("Preselect the Solstice Camp world type when creating a world. Set to false to preselect normal Minecraft worlds")
        .translation("config.solsticevigil.camp_by_default").define("camp_by_default", true);
    public static final ModConfigSpec CLIENT_SPEC = CLIENT.build();

    /** Reglas con las que empezó una Vigil. */
    public record Rules(double duration, double heatLoss, double creatures, boolean boss) {
        public static final Rules DEFAULT = new Rules(1, 1, 1, true);
        public static final Codec<Rules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("duration").forGetter(Rules::duration),
            Codec.DOUBLE.fieldOf("heat_loss").forGetter(Rules::heatLoss),
            Codec.DOUBLE.fieldOf("creatures").forGetter(Rules::creatures),
            Codec.BOOL.fieldOf("boss").forGetter(Rules::boss)
        ).apply(i, Rules::new));
    }

    public static Rules rules() {
        return SERVER_SPEC.isLoaded() ? new Rules(DURATION.get(), HEAT_LOSS.get(), CREATURES.get(), BOSS.get()) : Rules.DEFAULT;
    }

    public static double distanceBetweenVigils() {
        return SERVER_SPEC.isLoaded() ? DISTANCE.get() : Balance.MIN_VIGIL_DISTANCE;
    }

    public static boolean allows(Level level) {
        return SERVER_SPEC.isLoaded() ? DIMENSIONS.get().contains(level.dimension().identifier().toString()) : level.dimension() == Level.OVERWORLD;
    }

    public static float fog() {
        return CLIENT_SPEC.isLoaded() ? FOG.get() / 100F : 1;
    }

    public static boolean reducedParticles() {
        return CLIENT_SPEC.isLoaded() && REDUCED_PARTICLES.get();
    }

    public static boolean showBar() {
        return !CLIENT_SPEC.isLoaded() || SHOW_BAR.get();
    }

    public static boolean campByDefault() {
        return !CLIENT_SPEC.isLoaded() || CAMP_BY_DEFAULT.get();
    }

    private Config() {}
}
