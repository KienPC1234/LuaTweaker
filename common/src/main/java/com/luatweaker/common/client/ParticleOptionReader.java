package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Low-level option readers for {@link ParticleOptionsResolver}.
 */
final class ParticleOptionReader {

    private static final String DEFAULT_NAMESPACE = "minecraft:";
    private static final int HEX_RGB_LENGTH = 6;
    private static final int HEX_RADIX = 16;
    private static final float MAX_COLOR_CHANNEL = 255.0f;
    private static final float MIN_DUST_SCALE = 0.01f;
    private static final float MAX_DUST_SCALE = 4.0f;

    private ParticleOptionReader() {}

    @Nullable
    static ResourceLocation parseLocation(String raw, String warnPrefix) {
        String trimmed = raw.trim();
        ResourceLocation location = trimmed.contains(":")
                ? ResourceLocation.tryParse(trimmed)
                : ResourceLocation.tryParse(DEFAULT_NAMESPACE + trimmed);
        if (location == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, warnPrefix + raw + "'");
        }
        return location;
    }

    static Vector3f readColor(@Nullable ILuaTable options, String primaryKey, String altKey,
                              String[] parts, int inlineIndex, Vector3f fallback) {
        Vector3f fromTable = readTableColor(options, primaryKey, altKey);
        if (fromTable != null) {
            return fromTable;
        }
        if (parts.length > inlineIndex) {
            return parseHexColor(parts[inlineIndex], fallback);
        }
        return fallback;
    }

    @Nullable
    private static Vector3f readTableColor(@Nullable ILuaTable options, String primaryKey, String altKey) {
        if (options == null) {
            return null;
        }
        ILuaValue val = firstPresent(options, primaryKey, altKey);
        if (val != null && val.isString()) {
            return parseHexColor(val.asString(), null);
        }
        return readRgbChannels(options);
    }

    @Nullable
    private static ILuaValue firstPresent(ILuaTable options, String primaryKey, String altKey) {
        ILuaValue primary = options.rawget(primaryKey);
        if (primary != null && !primary.isNil()) {
            return primary;
        }
        ILuaValue alt = options.rawget(altKey);
        return (alt != null && !alt.isNil()) ? alt : null;
    }

    @Nullable
    private static Vector3f readRgbChannels(ILuaTable options) {
        ILuaValue r = options.rawget("r");
        ILuaValue g = options.rawget("g");
        ILuaValue b = options.rawget("b");
        if (r != null && r.isNumber() && g != null && g.isNumber() && b != null && b.isNumber()) {
            return new Vector3f(clampUnit((float) r.asDouble()), clampUnit((float) g.asDouble()),
                    clampUnit((float) b.asDouble()));
        }
        return null;
    }

    @Nullable
    private static Vector3f parseHexColor(String raw, @Nullable Vector3f fallback) {
        String hex = raw.trim();
        if (hex.startsWith("0x") || hex.startsWith("0X")) {
            hex = hex.substring(2);
        }
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        if (hex.length() != HEX_RGB_LENGTH) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Particle] expected #RRGGBB color, got '" + raw + "'");
            return fallback;
        }
        try {
            int rgb = Integer.parseInt(hex, HEX_RADIX);
            return new Vector3f(
                    ((rgb >> 16) & 0xFF) / MAX_COLOR_CHANNEL,
                    ((rgb >> 8) & 0xFF) / MAX_COLOR_CHANNEL,
                    (rgb & 0xFF) / MAX_COLOR_CHANNEL);
        } catch (NumberFormatException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Particle] invalid hex color '" + raw + "': " + e.getMessage());
            return fallback;
        }
    }

    static float readFloat(@Nullable ILuaTable options, String key,
                           String[] parts, int inlineIndex, float fallback) {
        if (options != null) {
            ILuaValue val = options.rawget(key);
            if (val != null && val.isNumber()) {
                double d = val.asDouble();
                return Double.isFinite(d) ? (float) d : fallback;
            }
        }
        if (parts.length > inlineIndex) {
            try {
                float parsed = Float.parseFloat(parts[inlineIndex]);
                return Float.isFinite(parsed) ? parsed : fallback;
            } catch (NumberFormatException e) {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "[Particle] invalid numeric option '" + parts[inlineIndex] + "'");
            }
        }
        return fallback;
    }

    @Nullable
    static String readString(@Nullable ILuaTable options, String key, int inlineIndex, String... parts) {
        if (options != null) {
            ILuaValue val = options.rawget(key);
            if (val != null && val.isString() && !val.asString().isBlank()) {
                return val.asString();
            }
        }
        if (parts.length > inlineIndex && !parts[inlineIndex].isBlank()) {
            return parts[inlineIndex];
        }
        return null;
    }

    static float clampScale(float scale) {
        return Math.max(MIN_DUST_SCALE, Math.min(MAX_DUST_SCALE, scale));
    }

    private static float clampUnit(float channel) {
        return Math.max(0.0f, Math.min(1.0f, channel));
    }
}
