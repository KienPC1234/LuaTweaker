package com.luatweaker.common.content;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Bogged;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class MobParentRegistry {

    private MobParentRegistry() {
    }
    @FunctionalInterface
    public interface EntityFactory {
        Mob create(EntityType<?> type, Level level);
    }
    public record MobParentAdapter(
            String id,
            EntityFactory factory,
            Supplier<AttributeSupplier.Builder> attributeSupplier
    ) {}

    private static final Map<String, MobParentAdapter> REGISTRY = new ConcurrentHashMap<>();
    private static final String DEFAULT_PARENT = "zombie";

    static {
        registerDefaults();
    }

    @SuppressWarnings("unchecked")
    private static void registerDefaults() {
        // Zombie (Default Fallback)
        register("zombie",
                (type, level) -> new Zombie((EntityType) type, level),
                Zombie::createAttributes
        );

        // Creeper
        register("creeper",
                (type, level) -> new Creeper((EntityType) type, level),
                Creeper::createAttributes
        );

        // Skeleton
        register("skeleton",
                (type, level) -> new Skeleton((EntityType) type, level),
                Skeleton::createAttributes
        );

        // Stray
        register("stray",
                (type, level) -> new Stray((EntityType) type, level),
                Skeleton::createAttributes
        );

        // Wither Skeleton
        register("wither_skeleton",
                (type, level) -> new WitherSkeleton((EntityType) type, level),
                WitherSkeleton::createAttributes
        );

        // Bogged
        register("bogged",
                (type, level) -> new Bogged((EntityType) type, level),
                Bogged::createAttributes
        );

        // Iron Golem
        register("iron_golem",
                (type, level) -> new IronGolem((EntityType) type, level),
                IronGolem::createAttributes
        );
        registerAlias("golem", "iron_golem");

        // Snow Golem
        register("snow_golem",
                (type, level) -> new SnowGolem((EntityType) type, level),
                SnowGolem::createAttributes
        );

        // Spider
        register("spider",
                (type, level) -> new Spider((EntityType) type, level),
                Spider::createAttributes
        );

        // Pig
        register("pig",
                (type, level) -> new Pig((EntityType) type, level),
                Pig::createAttributes
        );

        // Cow
        register("cow",
                (type, level) -> new Cow((EntityType) type, level),
                Cow::createAttributes
        );

        // Sheep
        register("sheep",
                (type, level) -> new Sheep((EntityType) type, level),
                Sheep::createAttributes
        );

        // Chicken
        register("chicken",
                (type, level) -> new Chicken((EntityType) type, level),
                Chicken::createAttributes
        );

        // Villager
        register("villager",
                (type, level) -> new Villager((EntityType) type, level),
                Villager::createAttributes
        );

        // Wandering Trader
        register("wandering_trader",
                (type, level) -> new WanderingTrader((EntityType) type, level),
                Villager::createAttributes
        );

        // Slime
        register("slime",
                (type, level) -> new Slime((EntityType) type, level),
                Monster::createMonsterAttributes
        );

        // Witch
        register("witch",
                (type, level) -> new Witch((EntityType) type, level),
                Witch::createAttributes
        );

        // Blaze
        register("blaze",
                (type, level) -> new Blaze((EntityType) type, level),
                Blaze::createAttributes
        );

        // Enderman
        register("enderman",
                (type, level) -> new EnderMan((EntityType) type, level),
                EnderMan::createAttributes
        );

        // Wolf
        register("wolf",
                (type, level) -> new Wolf((EntityType) type, level),
                Wolf::createAttributes
        );

        // Fox
        register("fox",
                (type, level) -> new Fox((EntityType) type, level),
                Fox::createAttributes
        );

        // Cat
        register("cat",
                (type, level) -> new Cat((EntityType) type, level),
                Cat::createAttributes
        );

        // Frog
        register("frog",
                (type, level) -> new Frog((EntityType) type, level),
                Frog::createAttributes
        );

        // Bee
        register("bee",
                (type, level) -> new Bee((EntityType) type, level),
                Bee::createAttributes
        );

        // Goat
        register("goat",
                (type, level) -> new Goat((EntityType) type, level),
                Goat::createAttributes
        );

        // Drowned
        register("drowned",
                (type, level) -> new Drowned((EntityType) type, level),
                Drowned::createAttributes
        );

        // Husk
        register("husk",
                (type, level) -> new Husk((EntityType) type, level),
                Husk::createAttributes
        );

        // Piglin
        register("piglin",
                (type, level) -> new Piglin((EntityType) type, level),
                Piglin::createAttributes
        );

        // Zombified Piglin
        register("zombified_piglin",
                (type, level) -> new ZombifiedPiglin((EntityType) type, level),
                ZombifiedPiglin::createAttributes
        );

        // Phantom
        register("phantom",
                (type, level) -> new Phantom((EntityType) type, level),
                Monster::createMonsterAttributes
        );

        // Ghast
        register("ghast",
                (type, level) -> new Ghast((EntityType) type, level),
                Ghast::createAttributes
        );

        // Silverfish
        register("silverfish",
                (type, level) -> new Silverfish((EntityType) type, level),
                Silverfish::createAttributes
        );

        // Warden
        register("warden",
                (type, level) -> new Warden((EntityType) type, level),
                Warden::createAttributes
        );
    }

    public static void register(String id, EntityFactory factory, Supplier<AttributeSupplier.Builder> attributeSupplier) {
        try {
            REGISTRY.put(id.toLowerCase(Locale.ROOT), new MobParentAdapter(id.toLowerCase(Locale.ROOT), factory, attributeSupplier));
        } catch (LinkageError t) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Mob adapter [" + id + "] is not supported in this MC version environment: " + t.getMessage());
        }
    }

    public static void registerAlias(String alias, String target) {
        MobParentAdapter adapter = REGISTRY.get(target);
        if (adapter != null) {
            REGISTRY.put(alias.toLowerCase(Locale.ROOT), adapter);
        }
    }

    public static boolean isSupported(String parentId) {
        if (parentId == null || parentId.isBlank()) { return false; }
        String clean = parentId.toLowerCase(Locale.ROOT).replace("minecraft:", "");
        return REGISTRY.containsKey(clean);
    }

    public static MobParentAdapter getAdapter(String parentId) {
        if (parentId == null || parentId.isBlank()) {
            return REGISTRY.get(DEFAULT_PARENT);
        }
        String clean = parentId.strip().toLowerCase(Locale.ROOT).replace("minecraft:", "");
        MobParentAdapter adapter = REGISTRY.get(clean);
        if (adapter == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Requested mob parent [" + parentId + "] is NOT supported in current version/environment. Falling back to '" + DEFAULT_PARENT + "'.");
            return REGISTRY.get(DEFAULT_PARENT);
        }
        return adapter;
    }

    public static Set<String> getSupportedMobs() {
        return Collections.unmodifiableSet(REGISTRY.keySet());
    }
}
