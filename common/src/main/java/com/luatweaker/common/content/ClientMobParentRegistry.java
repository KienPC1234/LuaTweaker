package com.luatweaker.common.content;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import net.minecraft.client.renderer.entity.BlazeRenderer;
import net.minecraft.client.renderer.entity.ChickenRenderer;
import net.minecraft.client.renderer.entity.CowRenderer;
import net.minecraft.client.renderer.entity.CreeperRenderer;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.IronGolemRenderer;
import net.minecraft.client.renderer.entity.PigRenderer;
import net.minecraft.client.renderer.entity.SheepRenderer;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.renderer.entity.SlimeRenderer;
import net.minecraft.client.renderer.entity.SnowGolemRenderer;
import net.minecraft.client.renderer.entity.SpiderRenderer;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientMobParentRegistry {
    private static final String FALLBACK_RENDERER = "zombie";


    private ClientMobParentRegistry() {
    }
    @FunctionalInterface
    public interface RendererFactory {
        EntityRenderer<?> create(EntityRendererProvider.Context ctx, ResourceLocation texture);
    }

    private static final Map<String, RendererFactory> RENDERERS = new ConcurrentHashMap<>();

    static {
        registerDefaults();
    }

    private static void register(String id, RendererFactory factory) {
        RENDERERS.put(id, factory);
    }

    public static RendererFactory getFactory(String id) {
        if (id == null) { return RENDERERS.get(FALLBACK_RENDERER); }
        String clean = id.toLowerCase(Locale.ROOT);
        RendererFactory factory = RENDERERS.get(clean);
        if (factory == null && !FALLBACK_RENDERER.equals(clean)) {
            LuaTweakerLog.get().warn(
                    LogStage.SYSTEM,
                    "No custom renderer for parent '" + id + "': falling back to the zombie renderer "
                            + "(visuals will be wrong). Use rig('humanoid' | 'quadruped') for a texture-driven generic renderer.");
            return RENDERERS.get(FALLBACK_RENDERER);
        }
        return factory != null ? factory : RENDERERS.get(FALLBACK_RENDERER);
    }

    private static void registerDefaults() {
        register(FALLBACK_RENDERER, (ctx, tex) -> new ZombieRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Zombie entity) { return tex; }
        });
        register("skeleton", (ctx, tex) -> new SkeletonRenderer<>(ctx) {
            @Override public ResourceLocation getTextureLocation(AbstractSkeleton entity) { return tex; }
        });
        register("creeper", (ctx, tex) -> new CreeperRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Creeper entity) { return tex; }
        });
        register("pig", (ctx, tex) -> new PigRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Pig entity) { return tex; }
        });
        register("cow", (ctx, tex) -> new CowRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Cow entity) { return tex; }
        });
        RendererFactory ironGolemFactory = (ctx, tex) -> new IronGolemRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(IronGolem entity) { return tex; }
        };
        register("iron_golem", ironGolemFactory);
        register("golem", ironGolemFactory);
        register("spider", (ctx, tex) -> new SpiderRenderer<>(ctx) {
            @Override public ResourceLocation getTextureLocation(Spider entity) { return tex; }
        });
        register("snow_golem", (ctx, tex) -> new SnowGolemRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(SnowGolem entity) { return tex; }
        });
        register("slime", (ctx, tex) -> new SlimeRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Slime entity) { return tex; }
        });
        register("blaze", (ctx, tex) -> new BlazeRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Blaze entity) { return tex; }
        });
        register("enderman", (ctx, tex) -> new EndermanRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(EnderMan entity) { return tex; }
        });
        register("chicken", (ctx, tex) -> new ChickenRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Chicken entity) { return tex; }
        });
        register("sheep", (ctx, tex) -> new SheepRenderer(ctx) {
            @Override public ResourceLocation getTextureLocation(Sheep entity) { return tex; }
        });
    }
}
