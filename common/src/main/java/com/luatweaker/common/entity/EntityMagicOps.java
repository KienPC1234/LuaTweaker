package com.luatweaker.common.entity;

import com.luatweaker.api.entity.IEntity;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cohesive helper for entity magic primitives: transient attribute modifiers,
 * absorption shields, invulnerability, and mob combat targeting.
 */
final class EntityMagicOps {

    private static final String LOG_PREFIX = "[Entity] ";

    private static final String DEFAULT_ATTRIBUTE_NAMESPACE = ResourceLocation.DEFAULT_NAMESPACE;
    private static final String DEFAULT_MODIFIER_NAMESPACE = "luatweaker";

    private EntityMagicOps() {}

    static @Nullable AttributeInstance attributeInstance(@Nullable Entity entity, @Nullable String attributeId) {
        if (!(entity instanceof LivingEntity living) || attributeId == null || attributeId.isBlank()) {
            return null;
        }
        ResourceLocation rl = parseId(attributeId, DEFAULT_ATTRIBUTE_NAMESPACE);
        if (rl == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "Invalid attribute id '" + attributeId + "'");
            return null;
        }
        var holder = BuiltInRegistries.ATTRIBUTE.getHolder(rl);
        if (holder.isEmpty()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "Unknown attribute '" + attributeId + "'");
            return null;
        }
        return living.getAttribute(holder.get());
    }

    static boolean addAttributeModifier(@Nullable Entity entity, @Nullable String attributeId,
                                        @Nullable String modifierId, double amount, @Nullable String operation) {
        if (!Double.isFinite(amount)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "addAttributeModifier ignored: non-finite amount " + amount);
            return false;
        }
        AttributeInstance instance = attributeInstance(entity, attributeId);
        if (instance == null) {
            return false;
        }
        ResourceLocation rl = parseId(modifierId, DEFAULT_MODIFIER_NAMESPACE);
        if (rl == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "addAttributeModifier ignored: invalid modifier id '" + modifierId + "'");
            return false;
        }
        AttributeModifier.Operation op = parseOperation(operation);
        if (op == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "addAttributeModifier ignored: unknown operation '" + operation
                            + "' (expected ADD_VALUE/ADD_MULTIPLIED_BASE/ADD_MULTIPLIED_TOTAL)");
            return false;
        }
        instance.addOrUpdateTransientModifier(new AttributeModifier(rl, amount, op));
        return true;
    }

    static boolean removeAttributeModifier(@Nullable Entity entity, @Nullable String attributeId,
                                           @Nullable String modifierId) {
        AttributeInstance instance = attributeInstance(entity, attributeId);
        if (instance == null) {
            return false;
        }
        ResourceLocation rl = parseId(modifierId, DEFAULT_MODIFIER_NAMESPACE);
        if (rl == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "removeAttributeModifier ignored: invalid modifier id '" + modifierId + "'");
            return false;
        }
        return instance.removeModifier(rl);
    }

    static boolean hasAttributeModifier(@Nullable Entity entity, @Nullable String attributeId,
                                        @Nullable String modifierId) {
        AttributeInstance instance = attributeInstance(entity, attributeId);
        if (instance == null) {
            return false;
        }
        ResourceLocation rl = parseId(modifierId, DEFAULT_MODIFIER_NAMESPACE);
        return rl != null && instance.hasModifier(rl);
    }

    static List<Map<String, Object>> getAttributeModifiers(@Nullable Entity entity, @Nullable String attributeId) {
        AttributeInstance instance = attributeInstance(entity, attributeId);
        if (instance == null) {
            return List.of();
        }
        var modifiers = instance.getModifiers();
        List<Map<String, Object>> out = new ArrayList<>(modifiers.size());
        for (AttributeModifier mod : modifiers) {
            out.add(Map.of(
                    "id", mod.id().toString(),
                    "amount", mod.amount(),
                    "operation", mod.operation().name()
            ));
        }
        return out;
    }

    static int clearAttributeModifiers(@Nullable Entity entity, @Nullable String attributeId) {
        AttributeInstance instance = attributeInstance(entity, attributeId);
        if (instance == null) {
            return 0;
        }
        int count = instance.getModifiers().size();
        instance.removeModifiers();
        return count;
    }

    static float getAbsorption(@Nullable Entity entity) {
        return entity instanceof LivingEntity living ? living.getAbsorptionAmount() : 0.0f;
    }

    static void setAbsorption(@Nullable Entity entity, float amount) {
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        if (!Float.isFinite(amount)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    LOG_PREFIX + "setAbsorption ignored: non-finite amount " + amount);
            return;
        }
        living.setAbsorptionAmount(Math.max(0.0f, amount));
    }

    static void setInvulnerable(@Nullable Entity entity, boolean invulnerable) {
        if (entity != null) {
            entity.setInvulnerable(invulnerable);
        }
    }

    static void setTarget(@Nullable Entity entity, @Nullable IEntity target) {
        if (entity instanceof Mob mob) {
            if (target != null && target.getRawEntity() instanceof LivingEntity livingTarget) {
                mob.setTarget(livingTarget);
            } else {
                mob.setTarget(null);
            }
        }
    }

    static void clearTarget(@Nullable Entity entity) {
        setTarget(entity, null);
    }

    static @Nullable ResourceLocation parseId(@Nullable String rawId, @NotNull String defaultNamespace) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        String trimmed = rawId.trim();
        return trimmed.contains(":")
                ? ResourceLocation.tryParse(trimmed)
                : ResourceLocation.tryParse(defaultNamespace + ":" + trimmed);
    }

    private static @Nullable AttributeModifier.Operation parseOperation(@Nullable String operation) {
        if (operation == null || operation.isBlank()) {
            return AttributeModifier.Operation.ADD_VALUE;
        }
        String normalized = operation.trim().toUpperCase(Locale.ROOT);
        try {
            return AttributeModifier.Operation.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
