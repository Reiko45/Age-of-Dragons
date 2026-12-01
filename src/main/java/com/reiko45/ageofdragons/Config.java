package com.reiko45.ageofdragons;

import com.reiko45.ageofdragons.entity.DragonTier;
import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common config ({@code config/age_of_dragons-common.toml}). Change dragon balance here without recompiling.
 */
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final TierStats[] TIERS = new TierStats[DragonTier.MAX];

    static {
        BUILDER.comment("Stats for each dragon tier. Higher tiers should be bigger, stronger and tougher.",
                "Health above 1024 is allowed: the mod raises vanilla's max-health cap.").push("tiers");
        for (DragonTier tier : DragonTier.values()) {
            TIERS[tier.ordinal()] = new TierStats(BUILDER, tier);
        }
        BUILDER.pop();
    }

    // Spawning
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> TIER_SPAWN_WEIGHTS;
    public static final ModConfigSpec.IntValue NETHER_MIN_TIER;
    public static final ModConfigSpec.BooleanValue DIFFICULTY_TIER_BONUS;

    // Growth
    public static final ModConfigSpec.BooleanValue GROWTH_ENABLED;
    public static final ModConfigSpec.ConfigValue<List<? extends Integer>> GROWTH_POINTS_TO_NEXT_TIER;
    public static final ModConfigSpec.IntValue PASSIVE_GROWTH_INTERVAL;
    public static final ModConfigSpec.DoubleValue PLAYER_KILL_GROWTH_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue HUNT_ANIMALS;

    // Breath
    public static final ModConfigSpec.BooleanValue BREATH_SETS_FIRES;

    // Sounds
    public static final ModConfigSpec.DoubleValue ROAR_VOLUME;

    static {
        BUILDER.comment("Natural spawning").push("spawning");
        TIER_SPAWN_WEIGHTS = BUILDER
                .comment("Relative chance of a naturally spawned dragon being tier 1, 2, 3, 4, 5 (five numbers).")
                .defineList("tierWeights", List.of(45, 28, 15, 8, 4), () -> 0, o -> o instanceof Integer i && i >= 0);
        NETHER_MIN_TIER = BUILDER
                .comment("Dragons spawning in the Nether are always at least this tier.")
                .defineInRange("netherMinimumTier", 3, 1, 5);
        DIFFICULTY_TIER_BONUS = BUILDER
                .comment("High local difficulty (Hard mode, late game) gives a chance to roll one tier higher.")
                .define("difficultyTierBonus", true);
        BUILDER.pop();

        BUILDER.comment("Dragons grow up through the tiers by hunting (and slowly over time).").push("growth");
        GROWTH_ENABLED = BUILDER.comment("Whether dragons can grow to higher tiers.").define("enabled", true);
        GROWTH_POINTS_TO_NEXT_TIER = BUILDER
                .comment("Growth points needed to go from tier 1->2, 2->3, 3->4, 4->5 (four numbers).",
                        "A kill gives points equal to the victim's max health.")
                .defineList("pointsToNextTier", List.of(150, 400, 900, 2000), () -> 100, o -> o instanceof Integer i && i > 0);
        PASSIVE_GROWTH_INTERVAL = BUILDER
                .comment("Ticks between passive +1 growth point (20 ticks = 1 second). 0 disables passive growth.")
                .defineInRange("passiveGrowthIntervalTicks", 600, 0, Integer.MAX_VALUE);
        PLAYER_KILL_GROWTH_MULTIPLIER = BUILDER
                .comment("Growth point multiplier for killing a player.")
                .defineInRange("playerKillMultiplier", 2.0, 0.0, 100.0);
        HUNT_ANIMALS = BUILDER
                .comment("Whether dragons hunt animals (which feeds their growth).")
                .define("huntAnimals", true);
        BUILDER.pop();

        BUILDER.comment("Sounds").push("sounds");
        ROAR_VOLUME = BUILDER
                .comment("How loud a dragon's roar is up close (1.0 = full volume). Bigger dragons are a little louder.",
                        "Your own Hostile Creatures volume slider still applies on top.")
                .defineInRange("roarVolume", 0.45, 0.0, 1.0);
        BUILDER.pop();

        BUILDER.comment("Fire breath").push("breath");
        BREATH_SETS_FIRES = BUILDER
                .comment("Whether fire breath sets blocks on fire. Also requires the mobGriefing gamerule.")
                .define("setsFires", true);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }

    public static TierStats tier(int level) {
        return TIERS[DragonTier.clamp(level) - 1];
    }

    /** Growth points needed to leave {@code level}, or -1 if the tier is already the highest. */
    public static int pointsToLeaveTier(int level) {
        if (level >= DragonTier.MAX) {
            return -1;
        }
        List<? extends Integer> list = GROWTH_POINTS_TO_NEXT_TIER.get();
        int index = level - 1;
        return index < list.size() ? list.get(index) : list.get(list.size() - 1);
    }

    public static int spawnWeight(int level) {
        List<? extends Integer> list = TIER_SPAWN_WEIGHTS.get();
        int index = level - 1;
        return index < list.size() ? list.get(index) : 0;
    }

    public static final class TierStats {
        public final ModConfigSpec.DoubleValue health;
        public final ModConfigSpec.DoubleValue attackDamage;
        public final ModConfigSpec.DoubleValue armor;
        public final ModConfigSpec.DoubleValue armorToughness;
        public final ModConfigSpec.DoubleValue knockbackResistance;
        public final ModConfigSpec.DoubleValue scale;
        public final ModConfigSpec.DoubleValue movementSpeed;
        public final ModConfigSpec.DoubleValue flyingSpeed;
        public final ModConfigSpec.DoubleValue breathDamage;
        public final ModConfigSpec.DoubleValue breathLength;
        public final ModConfigSpec.IntValue breathDuration;
        public final ModConfigSpec.IntValue breathCooldown;
        public final ModConfigSpec.IntValue experience;

        TierStats(ModConfigSpec.Builder b, DragonTier d) {
            b.comment("Tier " + d.level + " (" + d.id + ")").push("tier" + d.level);
            health = b.comment("Max health (1 heart = 2).").defineInRange("health", d.health, 1.0, 100_000.0);
            attackDamage = b.comment("Bite/claw damage.").defineInRange("attackDamage", d.attackDamage, 0.0, 2048.0);
            armor = b.defineInRange("armor", d.armor, 0.0, 30.0);
            armorToughness = b.defineInRange("armorToughness", d.armorToughness, 0.0, 20.0);
            knockbackResistance = b.defineInRange("knockbackResistance", d.knockbackResistance, 0.0, 1.0);
            scale = b.comment("Size multiplier for the hitbox and model (1.0 = a 1.6 x 1.3 block hitbox). The tier 3",
                    "default (2.7) is about the size of a Skyrim dragon: ~16 blocks long, ~16 block wingspan.")
                    .defineInRange("size", d.scale, 0.25, 16.0);
            movementSpeed = b.comment("Walking speed.").defineInRange("movementSpeed", d.movementSpeed, 0.0, 2.0);
            flyingSpeed = b.comment("Flying speed in blocks per tick.").defineInRange("flyingSpeed", d.flyingSpeed, 0.0, 4.0);
            breathDamage = b.comment("Fire breath damage per hit (hits twice a second).").defineInRange("breathDamage", d.breathDamage, 0.0, 2048.0);
            breathLength = b.comment("How far the fire stream reaches, in blocks.").defineInRange("breathLength", d.breathLength, 1.0, 64.0);
            breathDuration = b.comment("How long one breath lasts, in ticks.").defineInRange("breathDurationTicks", d.breathDuration, 1, 400);
            breathCooldown = b.comment("Ticks between breaths.").defineInRange("breathCooldownTicks", d.breathCooldown, 0, 2400);
            experience = b.comment("Experience dropped on death.").defineInRange("experience", d.experience, 0, 100_000);
            b.pop();
        }
    }
}
