package com.reiko45.ageofdragons.gametest;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.Config;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonTier;
import com.reiko45.ageofdragons.registry.ModEntities;
import com.reiko45.ageofdragons.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Run with {@code ./gradlew runGameTestServer}. All tests use a 15x10x15 stone-floored arena
 * ({@code data/age_of_dragons/structure/dragon_arena.nbt}).
 */
@GameTestHolder(AgeOfDragons.MODID)
@PrefixGameTestTemplate(false)
public final class DragonGameTests {
    private static final String ARENA = "dragon_arena";
    // Positions are relative to the structure block, which sits one block below the arena floor (floor = y 1).
    private static final BlockPos CENTER = new BlockPos(7, 2, 7);
    private static final double EPSILON = 1.0E-3;

    private DragonGameTests() {
    }

    /** Every tier gets exactly its configured stats, and each tier is strictly bigger and tougher than the last. */
    @GameTest(template = ARENA)
    public static void tierStatsScaleUp(GameTestHelper helper) {
        double lastHealth = 0;
        double lastDamage = 0;
        double lastWidth = 0;
        for (DragonTier tier : DragonTier.values()) {
            DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
            dragon.setNoAi(true);
            dragon.setTier(tier.level, true);

            assertClose(helper, tier.health, dragon.getMaxHealth(), "tier " + tier.level + " max health");
            assertClose(helper, tier.health, dragon.getHealth(), "tier " + tier.level + " starts at full health");
            assertClose(helper, tier.attackDamage, dragon.getAttributeValue(Attributes.ATTACK_DAMAGE), "tier " + tier.level + " attack damage");
            assertClose(helper, tier.armor, dragon.getAttributeValue(Attributes.ARMOR), "tier " + tier.level + " armor");
            assertClose(helper, tier.scale, dragon.getScale(), "tier " + tier.level + " scale");
            assertClose(helper, DragonEntity.BASE_WIDTH * tier.scale, dragon.getBbWidth(), "tier " + tier.level + " hitbox width");

            helper.assertTrue(dragon.getMaxHealth() > lastHealth, "tier " + tier.level + " should have more health than the tier below");
            helper.assertTrue(dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) > lastDamage, "tier " + tier.level + " should hit harder");
            helper.assertTrue(dragon.getBbWidth() > lastWidth, "tier " + tier.level + " should be bigger");
            lastHealth = dragon.getMaxHealth();
            lastDamage = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE);
            lastWidth = dragon.getBbWidth();
            dragon.discard();
        }
        helper.succeed();
    }

    /** Vanilla caps max health at 1024; tier 5 must really have 2000. */
    @GameTest(template = ARENA)
    public static void maxHealthCapRaised(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(5, true);
        assertClose(helper, 2000.0, dragon.getMaxHealth(), "tier 5 max health above vanilla's 1024 cap");
        helper.succeed();
    }

    /** {@code /summon age_of_dragons:dragon ~ ~ ~ {Tier:4}} gives a full-health tier 4. */
    @GameTest(template = ARENA)
    public static void summonWithTierNbt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 pos = helper.absoluteVec(Vec3.atBottomCenterOf(CENTER));
        CompoundTag tag = new CompoundTag();
        tag.putString("id", AgeOfDragons.MODID + ":dragon");
        tag.putInt(DragonEntity.TAG_TIER, 4);
        tag.putBoolean("NoAI", true);
        Entity entity = EntityType.loadEntityRecursive(tag, level, e -> {
            e.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
            return e;
        });
        helper.assertTrue(entity instanceof DragonEntity, "summoned entity should be a dragon");
        level.addFreshEntity(entity);
        DragonEntity dragon = (DragonEntity) entity;
        helper.assertTrue(dragon.getTier() == 4, "summoned dragon should be tier 4, was " + dragon.getTier());
        assertClose(helper, DragonTier.ELDER.health, dragon.getHealth(), "summoned tier 4 health");
        helper.succeed();
    }

    /** The tier 5 spawn egg spawns a full-health tier 5, whatever tier the random roll picked first. */
    @GameTest(template = ARENA)
    public static void spawnEggSetsTier(GameTestHelper helper) {
        ItemStack egg = new ItemStack(ModItems.SPAWN_EGGS.get(4).get());
        DragonEntity dragon = ModEntities.DRAGON.get().spawn(helper.getLevel(), egg, null, helper.absolutePos(CENTER),
                MobSpawnType.SPAWN_EGG, true, false);
        helper.assertTrue(dragon != null, "egg should spawn a dragon");
        dragon.setNoAi(true);
        helper.assertTrue(dragon.getTier() == 5, "egg dragon should be tier 5, was " + dragon.getTier());
        assertClose(helper, DragonTier.ANCIENT.health, dragon.getHealth(), "egg tier 5 health");
        helper.succeed();
    }

    /** Enough growth points take a tier 1 dragon to tier 2 at full health, and it becomes persistent. */
    @GameTest(template = ARENA)
    public static void growthLevelsUp(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(1, true);
        dragon.hurt(helper.getLevel().damageSources().generic(), 50.0F);
        int needed = Config.pointsToLeaveTier(1);

        dragon.addGrowth(needed - 1);
        helper.assertTrue(dragon.getTier() == 1, "one point short should stay tier 1");
        helper.assertTrue(dragon.getGrowthPoints() == needed - 1, "growth points should be " + (needed - 1) + ", are " + dragon.getGrowthPoints());
        helper.assertTrue(dragon.hasRoomFor(2), "arena should have room for tier 2 at " + dragon.position());
        dragon.addGrowth(1);
        helper.assertTrue(dragon.getTier() == 2, "dragon should have grown to tier 2, is " + dragon.getTier());
        assertClose(helper, DragonTier.DRAKE.health, dragon.getHealth(), "grown dragon heals to tier 2 max");
        helper.assertTrue(dragon.hasGrown() && !dragon.removeWhenFarAway(1000.0), "grown dragons should not despawn");
        helper.succeed();
    }

    /** Kills feed growth: killing a pig gives points equal to its max health. */
    @GameTest(template = ARENA)
    public static void killsGiveGrowth(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(3, 2, 7));
        dragon.setNoAi(true);
        dragon.setTier(1, true);
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(7, 2, 7));
        int expected = (int) Math.ceil(pig.getMaxHealth());
        pig.hurt(dragon.damageSources().mobAttack(dragon), 1000.0F);
        helper.assertTrue(!pig.isAlive(), "pig should be dead");
        helper.assertTrue(dragon.getGrowthPoints() == expected, "kill should give " + expected + " growth, got " + dragon.getGrowthPoints());
        helper.succeed();
    }

    /** Fire breath damages and ignites a mob in front of the dragon. */
    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void fireBreathBurnsTarget(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(3, 2, 7));
        dragon.setNoAi(true);
        dragon.setTier(1, true);
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(7, 2, 7));
        pig.setNoAi(true);
        float pigHealth = pig.getHealth();
        dragon.setTarget(pig);
        dragon.getBreath().start();
        helper.assertTrue(dragon.isBreathing(), "dragon should be breathing");
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.getHealth() < pigHealth || !pig.isAlive(), "pig should be hurt by the breath");
            helper.assertTrue(pig.isOnFire() || !pig.isAlive(), "pig should be on fire");
        });
    }

    private static void assertClose(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < EPSILON, what + ": expected " + expected + " but was " + actual);
    }
}
