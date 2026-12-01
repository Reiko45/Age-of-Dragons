package com.reiko45.ageofdragons.entity;

/**
 * The five dragon tiers and their <b>default</b> stats. Every number here can be overridden in
 * {@code config/age_of_dragons-common.toml}; read live values through {@link com.reiko45.ageofdragons.Config}.
 *
 * <p>Sizes are Skyrim-like: every tier towers over the player, and tier 3 is about the size of a Skyrim dragon
 * (~16 blocks long with a ~16 block wingspan). Tier 1 is ~8 blocks long, tier 5 ~26.
 */
public enum DragonTier {
    //            name              scale  health  bite  armor tough  kbRes  walk   fly    breathDmg length dur cooldown xp   eggBg     eggSpots
    WHELP(1,      "whelp",          2.1,   200,    6,    4,    0,     0.2,   0.25,  0.50,  2.0,      10,   30,  140,     20,  0x3F7D3A, 0xC9E07A),
    DRAKE(2,      "drake",          2.4,   500,    10,   8,    2,     0.4,   0.27,  0.56,  3.0,      13,   35,  130,     50,  0x2B5C9E, 0x9FD3F2),
    WYRM(3,       "wyrm",           2.7,   1000,   15,   12,   4,     0.6,   0.29,  0.62,  4.5,      17,   40,  120,     100, 0x8E1F1A, 0xF29A3A),
    ELDER(4,      "elder_dragon",   3.2,   1500,   22,   16,   8,     0.8,   0.31,  0.68,  6.5,      22,   50,  110,     200, 0x2A1F3D, 0xB067E0),
    ANCIENT(5,    "ancient_dragon", 3.8,   2000,   30,   20,   12,    1.0,   0.33,  0.74,  9.0,      28,   60,  100,     400, 0x8A6A12, 0xFFF1A8);

    public static final int MIN = 1;
    public static final int MAX = 5;

    public final int level;
    public final String id;
    public final double scale;
    public final double health;
    public final double attackDamage;
    public final double armor;
    public final double armorToughness;
    public final double knockbackResistance;
    public final double movementSpeed;
    public final double flyingSpeed;
    public final double breathDamage;
    public final double breathLength;
    public final int breathDuration;
    public final int breathCooldown;
    public final int experience;
    public final int eggBackground;
    public final int eggHighlight;

    DragonTier(int level, String id, double scale, double health, double attackDamage, double armor, double armorToughness,
               double knockbackResistance, double movementSpeed, double flyingSpeed, double breathDamage, double breathLength,
               int breathDuration, int breathCooldown, int experience, int eggBackground, int eggHighlight) {
        this.level = level;
        this.id = id;
        this.scale = scale;
        this.health = health;
        this.attackDamage = attackDamage;
        this.armor = armor;
        this.armorToughness = armorToughness;
        this.knockbackResistance = knockbackResistance;
        this.movementSpeed = movementSpeed;
        this.flyingSpeed = flyingSpeed;
        this.breathDamage = breathDamage;
        this.breathLength = breathLength;
        this.breathDuration = breathDuration;
        this.breathCooldown = breathCooldown;
        this.experience = experience;
        this.eggBackground = eggBackground;
        this.eggHighlight = eggHighlight;
    }

    public static DragonTier of(int level) {
        return values()[clamp(level) - 1];
    }

    public static int clamp(int level) {
        return Math.max(MIN, Math.min(MAX, level));
    }
}
