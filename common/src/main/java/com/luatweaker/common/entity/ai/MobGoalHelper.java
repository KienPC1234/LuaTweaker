package com.luatweaker.common.entity.ai;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.common.interaction.EntitySpawner;
import com.luatweaker.common.mixin.MobAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsTargetGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class MobGoalHelper {
    private static final String NOT_A_MOB_SUFFIX = " is not a Mob!";
    private static final String NOT_A_PATHFINDERMOB_SUFFIX = " is not a PathfinderMob!";
    private static final String PRESET_LIVING = "living";

    private MobGoalHelper() {}

    private static GoalSelector goalSelector(Mob mob) {
        return ((MobAccessor) mob).getGoalSelector();
    }

    private static GoalSelector targetSelector(Mob mob) {
        return ((MobAccessor) mob).getTargetSelector();
    }

    public static void addCustomGoal(@NotNull IEntity entity, int priority, @NotNull ILuaTable goalTable, @NotNull ILuaEngine engine, boolean isTargetSelector) {
        if (entity.getRawEntity() instanceof Mob mob) {
            var goal = new MinecraftLuaGoal(goalTable, engine);
            if (isTargetSelector) {
                targetSelector(mob).addGoal(priority, goal);
            } else {
                goalSelector(mob).addGoal(priority, goal);
            }
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add custom AI goal: Entity " + entity + NOT_A_MOB_SUFFIX);
        }
    }

    public static void removeCustomGoal(@NotNull IEntity entity, @NotNull ILuaTable goalTable) {
        if (entity.getRawEntity() instanceof Mob mob) {
            removeGoalFromSelector(goalSelector(mob), goalTable);
            removeGoalFromSelector(targetSelector(mob), goalTable);
        }
    }

    private static void removeGoalFromSelector(GoalSelector selector, ILuaTable goalTable) {
        List<Goal> toRemove = new ArrayList<>();
        for (WrappedGoal wg : selector.getAvailableGoals()) {
            if (wg.getGoal() instanceof MinecraftLuaGoal lGoal && lGoal.getGoalTable().equals(goalTable)) {
                toRemove.add(wg.getGoal());
            }
        }
        for (Goal g : toRemove) {
            selector.removeGoal(g);
        }
    }

    public static void clearCustomGoals(@NotNull IEntity entity) {
        if (entity.getRawEntity() instanceof Mob mob) {
            clearAllGoalsFromSelector(goalSelector(mob));
            clearAllGoalsFromSelector(targetSelector(mob));
        }
    }

    private static void clearAllGoalsFromSelector(GoalSelector selector) {
        List<Goal> toRemove = new ArrayList<>();
        for (WrappedGoal wg : selector.getAvailableGoals()) {
            toRemove.add(wg.getGoal());
        }
        for (Goal g : toRemove) {
            selector.removeGoal(g);
        }
    }

    public static void addMeleeAttackGoal(@NotNull IEntity entity, int priority, double speed, boolean pauseWhenMobIdle) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            goalSelector(mob).addGoal(priority, new MeleeAttackGoal(mob, speed, pauseWhenMobIdle));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add MeleeAttackGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    public static void addFloatGoal(@NotNull IEntity entity, int priority) {
        if (entity.getRawEntity() instanceof Mob mob) {
            goalSelector(mob).addGoal(priority, new FloatGoal(mob));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add FloatGoal: Entity " + entity + NOT_A_MOB_SUFFIX);
        }
    }

    public static void addWanderGoal(@NotNull IEntity entity, int priority, double speed) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            goalSelector(mob).addGoal(priority,
                    new WaterAvoidingRandomStrollGoal(mob, speed));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add WanderGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    public static void addLookAtGoal(@NotNull IEntity entity, int priority, double distance, @NotNull String targetType) {
        if (entity.getRawEntity() instanceof Mob mob) {
            Class<? extends LivingEntity> clazz = resolveTargetClass(targetType, entity);
            if (clazz == null) {
                return;
            }
            goalSelector(mob).addGoal(priority,
                    new LookAtPlayerGoal(mob, clazz, (float) distance));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add LookAtGoal: Entity " + entity + NOT_A_MOB_SUFFIX);
        }
    }

    public static void addLookAroundGoal(@NotNull IEntity entity, int priority) {
        if (entity.getRawEntity() instanceof Mob mob) {
            goalSelector(mob).addGoal(priority, new RandomLookAroundGoal(mob));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add LookAroundGoal: Entity " + entity + NOT_A_MOB_SUFFIX);
        }
    }

    public static void addPanicGoal(@NotNull IEntity entity, int priority, double speed) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            goalSelector(mob).addGoal(priority, new PanicGoal(mob, speed));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add PanicGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    public static void addAvoidGoal(@NotNull IEntity entity, int priority, @NotNull String targetType,
                                    double distance, double walkSpeed, double sprintSpeed) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            Class<? extends LivingEntity> clazz = resolveTargetClass(targetType, entity);
            if (clazz == null) {
                return;
            }
            goalSelector(mob).addGoal(priority, new AvoidEntityGoal<>(
                    mob, clazz, (float) distance, walkSpeed, sprintSpeed));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add AvoidGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    public static void addLeapGoal(@NotNull IEntity entity, int priority, double strength) {
        if (entity.getRawEntity() instanceof Mob mob) {
            goalSelector(mob).addGoal(priority,
                    new LeapAtTargetGoal(mob, (float) strength));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add LeapGoal: Entity " + entity + NOT_A_MOB_SUFFIX);
        }
    }

    public static void addBreakDoorGoal(@NotNull IEntity entity, int priority, boolean hardOnly) {
        if (entity.getRawEntity() instanceof Mob mob) {
            goalSelector(mob).addGoal(priority, new BreakDoorGoal(mob,
                    difficulty -> !hardOnly || difficulty == Difficulty.HARD));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add BreakDoorGoal: Entity " + entity + NOT_A_MOB_SUFFIX);
        }
    }

    public static void addTemptGoal(@NotNull IEntity entity, int priority, double speed, @NotNull String itemId) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            ResourceLocation rl = itemId.contains(":")
                    ? ResourceLocation.tryParse(itemId)
                    : ResourceLocation.fromNamespaceAndPath("minecraft", itemId);
            Item item = rl == null
                    ? null
                    : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            if (item == null) {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "Cannot add TemptGoal: unknown item '" + itemId + "' for entity " + entity);
                return;
            }
            goalSelector(mob).addGoal(priority, new TemptGoal(
                    mob, speed, stack -> Objects.equals(stack.getItem(), item), false));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add TemptGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    public static void addMoveToTargetGoal(@NotNull IEntity entity, int priority, double speed, double maxDistance) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            goalSelector(mob).addGoal(priority,
                    new MoveTowardsTargetGoal(mob, speed, (float) maxDistance));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add MoveToTargetGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    /**
     * Shared target-class mapping for the look/avoid goals. Known names map to
     * exact classes; a resolvable entity id (vanilla or custom) falls back to
     * {@code LivingEntity} — broader than the named target, documented on the
     * API. Unknown names return {@code null} so callers warn and skip.
     */
    static Class<? extends LivingEntity> resolveTargetClass(
            @NotNull String targetTypeStr, @NotNull IEntity entity) {
        String lower = targetTypeStr == null ? "" : targetTypeStr.trim().toLowerCase(Locale.ROOT);
        switch (lower) {
            case "player", "players" -> {
                return Player.class;
            }
            case "monster", "mob", "monsters", "mobs" -> {
                return Monster.class;
            }
            case "animal", "animals" -> {
                return Animal.class;
            }
            case "villager", "villagers" -> {
                return AbstractVillager.class;
            }
            case "iron_golem", "golem" -> {
                return IronGolem.class;
            }
            case "living" -> {
                return LivingEntity.class;
            }
            default -> {
                Optional<EntityType<?>> optType =
                        EntitySpawner.resolveEntityType(targetTypeStr);
                if (optType.isPresent()) {
                    LuaTweakerLog.get().info(LogStage.SYSTEM,
                            "Target type '" + targetTypeStr + "' matches a custom entity: "
                                    + "using LivingEntity (look/avoid applies to all living).");
                    return LivingEntity.class;
                }
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "Unknown target type '" + targetTypeStr + "' for entity " + entity);
                return null;
            }
        }
    }

    public static List<Map<String, Object>> listGoals(@NotNull IEntity entity) {
        if (!(entity.getRawEntity() instanceof Mob mob)) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        collectGoals(out, "goal", goalSelector(mob));
        collectGoals(out, "target", targetSelector(mob));
        return out;
    }

    private static void collectGoals(List<Map<String, Object>> out, String side,
                                     GoalSelector selector) {
        for (WrappedGoal wrapped : selector.getAvailableGoals()) {
            out.add(buildGoalRow(side, wrapped));
        }
    }

    private static Map<String, Object> buildGoalRow(String side, WrappedGoal wrapped) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("side", side);
        row.put("priority", wrapped.getPriority());
        // Custom Lua goals report their script-given name (or "LuaGoal") so
        // listGoals stays useful as a behavior-tree debugger; vanilla goals
        // keep their class simple name as before.
        if (wrapped.getGoal() instanceof MinecraftLuaGoal luaGoal) {
            row.put("goal", "LuaGoal:" + luaGoal.getGoalName());
        } else {
            row.put("goal", wrapped.getGoal().getClass().getSimpleName());
        }
        row.put("running", wrapped.isRunning());
        return row;
    }

    public static void addHurtByTargetGoal(@NotNull IEntity entity, int priority) {
        if (entity.getRawEntity() instanceof PathfinderMob mob) {
            targetSelector(mob).addGoal(priority, new HurtByTargetGoal(mob));
        } else {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add HurtByTargetGoal: Entity " + entity + NOT_A_PATHFINDERMOB_SUFFIX);
        }
    }

    public static void addNearestAttackableTargetGoal(@NotNull IEntity entity, int priority, @NotNull String targetTypeStr) {
        if (!(entity.getRawEntity() instanceof Mob mob)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "Cannot add NearestAttackableTargetGoal: Entity " + entity + NOT_A_MOB_SUFFIX);
            return;
        }
        String lower = targetTypeStr.trim().toLowerCase(Locale.ROOT);
        Class<? extends LivingEntity> preset = presetTargetClass(lower);
        if (preset != null) {
            targetSelector(mob).addGoal(priority,
                    new NearestAttackableTargetGoal<>(mob, preset, true));
            return;
        }
        Optional<EntityType<?>> optType =
                EntitySpawner.resolveEntityType(targetTypeStr);
        if (optType.isEmpty()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "Cannot add NearestAttackableTargetGoal: Unknown target type '" + targetTypeStr + "' for entity " + entity);
            return;
        }
        EntityType<?> expectedType = optType.get();
        targetSelector(mob).addGoal(priority, new NearestAttackableTargetGoal<>(
                mob, LivingEntity.class, 10, true, false,
                living -> Objects.equals(living.getType(), expectedType)));
    }

    /** Maps a preset keyword to its target class; null means it is a custom entity id. */
    private static Class<? extends LivingEntity> presetTargetClass(String lower) {
        if ("player".equals(lower) || "players".equals(lower)) {
            return Player.class;
        }
        if ("monster".equals(lower) || "mob".equals(lower) || "monsters".equals(lower) || "mobs".equals(lower)) {
            return Monster.class;
        }
        if ("animal".equals(lower) || "animals".equals(lower)) {
            return Animal.class;
        }
        if ("villager".equals(lower) || "villagers".equals(lower)) {
            return AbstractVillager.class;
        }
        if ("iron_golem".equals(lower) || "golem".equals(lower)) {
            return IronGolem.class;
        }
        if (PRESET_LIVING.equals(lower)) {
            return LivingEntity.class;
        }
        return null;
    }
}
