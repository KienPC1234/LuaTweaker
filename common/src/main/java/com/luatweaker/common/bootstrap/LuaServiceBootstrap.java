package com.luatweaker.common.bootstrap;

import com.luatweaker.api.client.IGuiService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.modsync.IModSyncService;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.platform.IArchitecturyService;
import com.luatweaker.api.server.IServerService;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.client.ClientLuaBinding;
import com.luatweaker.client.ClientServiceImpl;
import com.luatweaker.client.HeadlessGuiService;
import com.luatweaker.client.ImGuiLuaBinding;
import com.luatweaker.client.ImGuiServiceImpl;
import com.luatweaker.client.KeyBindServiceImpl;
import com.luatweaker.client.ShaderLuaBinding;
import com.luatweaker.client.ShaderServiceImpl;
import com.luatweaker.command.CommandLuaBinding;
import com.luatweaker.common.client.MinecraftGuiService;
import com.luatweaker.common.client.MinecraftWorldRenderEventListener;
import com.luatweaker.common.modsync.ModSyncServiceImpl;
import com.luatweaker.common.network.CommonNetworkHandler;
import com.luatweaker.common.platform.ArchitecturyServiceImpl;
import com.luatweaker.common.recipe.CommonRecipeManager;
import com.luatweaker.common.server.ServerServiceImpl;
import com.luatweaker.content.ContentLuaBinding;
import com.luatweaker.content.ContentServiceImpl;
import com.luatweaker.content.DatapackServiceImpl;
import com.luatweaker.core.bind.LuaBinder;
import com.luatweaker.core.plugin.LuaTweakerPluginLoader;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.luatweaker.dimension.BiomesLuaBinding;
import com.luatweaker.dimension.DimensionLuaBinding;
import com.luatweaker.entities.AIGoalLuaBinding;
import com.luatweaker.entities.EntitiesLuaBinding;
import com.luatweaker.events.EventLuaBinding;
import com.luatweaker.interaction.InteractionLuaBinding;
import com.luatweaker.interaction.ParticleLuaBinding;
import com.luatweaker.interaction.ParticleServiceImpl;
import com.luatweaker.interception.InterceptionLuaBinding;
import com.luatweaker.interception.InterceptionServiceImpl;
import com.luatweaker.loot.LootLuaBinding;
import com.luatweaker.loot.LootServiceImpl;
import com.luatweaker.math.MathLuaBinding;
import com.luatweaker.network.NetworkLuaBinding;
import com.luatweaker.network.NetworkServiceImpl;
import com.luatweaker.noise.NoiseLuaBinding;
import com.luatweaker.recipes.RecipesLuaBinding;
import com.luatweaker.spawn.SpawnRuleLuaBinding;
import com.luatweaker.storage.StorageLuaBinding;
import com.luatweaker.storage.StorageServiceImpl;
import com.luatweaker.structures.StructureLuaBinding;
import com.luatweaker.structures.StructureServiceImpl;
import com.luatweaker.tasks.TaskLuaBinding;
import com.luatweaker.tasks.TaskServiceImpl;
import com.luatweaker.text.TextLuaBinding;
import com.luatweaker.text.TextServiceImpl;
import com.luatweaker.update.UpdateLuaBinding;
import com.luatweaker.update.UpdateServiceImpl;
import com.luatweaker.update.WebServiceImpl;
import com.luatweaker.worldgen.WorldgenLuaBinding;
import com.luatweaker.worldgen.WorldgenServiceImpl;
import org.jetbrains.annotations.NotNull;
import org.luava.runtime.LuaException;

import java.io.File;
import java.util.ServiceConfigurationError;

public final class LuaServiceBootstrap {

    private LuaServiceBootstrap() {}

    /**
     * Server-side control surfaces: status/kick primitives plus the LuaMod
     * sync handshake (required mods, client reports, enforcement mode).
     */
    private static void registerServerControlServices(@NotNull ILuaEngine engine) {
        LuaBinder.bind(engine, "Server",
                new ServerServiceImpl(),
                IServerService.class, "ServerService");
        LuaBinder.bind(engine, "ModSync",
                new ModSyncServiceImpl(),
                IModSyncService.class, "ModSyncService");
        LuaBinder.bind(engine, "Architectury",
                new ArchitecturyServiceImpl(),
                IArchitecturyService.class, "ArchitecturyService");
    }

    /**
     * Registers all standard services into the provided Lua engine.
     * This ensures that all modules (Tasks, Interception, Storage, Client, Network, etc.)
     * are uniformly accessible via Mod:GetService(...) in both Server and Client script phases.
     */
    public static void registerAllServices(
            @NotNull ILuaEngine engine,
            @NotNull ContentServiceImpl contentService,
            @NotNull DatapackServiceImpl datapackService,
            @NotNull CommonRecipeManager recipeManager
    ) {
        // 1. Content & Datapack Services
        ContentLuaBinding.registerBindings(engine, contentService, datapackService);

        // 2. Entities & AI Goals
        EntitiesLuaBinding.registerBindings(engine);
        AIGoalLuaBinding.registerBindings(engine);

        // 3. Interaction & Workspace
        InteractionLuaBinding.registerBindings(engine);

        // 3a. Low-level particle primitives (shapes + Bezier paths)
        ParticleLuaBinding.registerBindings(engine, new ParticleServiceImpl());

        // 4. Events System
        EventLuaBinding.registerBindings(engine);

        // 5. Roblox Spatial Math & Utilities
        MathLuaBinding.registerBindings(engine);

        // 5a. Minecraft text components (literal/translate/keybind/score + styles)
        TextLuaBinding.registerBindings(
                engine, new TextServiceImpl());

        // 6. Roblox BSON Storage (World, Player, Session)
        StorageLuaBinding.registerBindings(engine, new StorageServiceImpl(engine));

        // 7. Network Service (Rocket RemoteEvents & RemoteFunctions)
        NetworkServiceImpl networkService = new NetworkServiceImpl(engine);
        CommonNetworkHandler.setServerNetworkService(networkService);
        NetworkLuaBinding.registerBindings(engine, networkService);

        // 8. Task Service (Roblox task.spawn, task.delay, task.wait)
        TaskServiceImpl taskService = new TaskServiceImpl();
        TaskLuaBinding.registerBindings(engine, taskService);

        // 9. Recipe Interception Service (Anvil, Brewing, Villager Trade)
        // Publish the active recipe manager so the client-side compatibility constructor
        // (LuaTweakerMod.onClientSetup) resolves the same delegate as this engine.
        LuaServiceRegistry.register(
            InterceptionServiceImpl.RECIPE_SERVICE_KEY, recipeManager);
        InterceptionServiceImpl interceptionService = new InterceptionServiceImpl(recipeManager);
        InterceptionLuaBinding.registerBindings(engine, interceptionService);

        // 9a. Loot Service (Mob Drops, Chest Loot, Block Drops, Fishing)
        LootServiceImpl lootService = new LootServiceImpl();
        LootLuaBinding.registerBindings(engine, lootService);
        engine.registerService("LootServiceImpl", lootService);

        // 9b. Worldgen Service (Ores, Vegetation, Biome Features)
        WorldgenServiceImpl worldgenService = new WorldgenServiceImpl();
        WorldgenLuaBinding.registerBindings(engine, worldgenService);
        engine.registerService("WorldgenServiceImpl", worldgenService);

        // 9b1. Noise Service (fBm, ridged, domain warp, voronoi, simplex for terrain generation)
        NoiseLuaBinding.registerBindings(engine);

        // 9b2. Dimension Service (custom dimensions with Lua terrain generation)
        DimensionLuaBinding.registerBindings(engine);

        // 9b3. Biome customization (entity spawn entries inside biomes)
        BiomesLuaBinding.registerBindings(engine);

        // 9b4. Full-control spawn handlers (the Lua code decides every spawn)
        SpawnRuleLuaBinding.registerBindings(engine);

        // 9b5. Structures Service (single-template NBT structures, validated registry)
        StructureServiceImpl structureService = new StructureServiceImpl();
        StructureLuaBinding.registerBindings(engine, structureService);

        // 9b. Server-side command registration (Commands:Register for /lt sub-commands)
        CommandLuaBinding.registerBindings(engine);

        // 9b1. Server status/control primitives (players, TPS/MSPT, broadcast, kick)
        // plus mod-sync primitives (required mods, client reports, enforcement).
        registerServerControlServices(engine);

        // 9c. Update Checker (declarative, default for every mod) + Web Service
        // (HTTP GET locked behind the 'net.http' manifest permission).
        UpdateServiceImpl updateService = new UpdateServiceImpl(engine);
        WebServiceImpl webService = new WebServiceImpl(engine);
        UpdateLuaBinding.registerBindings(engine, updateService, webService);

        // 10. Client Visual & Audio Effects (Camera, Particle, Sound, Screen Flash, KeyBinds, GUI)
        ClientServiceImpl clientService = new ClientServiceImpl();
        KeyBindServiceImpl keyBindService = new KeyBindServiceImpl();
        
        boolean isDedicatedServer = Platform.isInitialized() && Platform.getContent().isDedicatedServer();
        // One GuiService surface everywhere. The client implementation references
        // client-only Minecraft classes, so a dedicated server gets the Minecraft-free
        // headless implementation instead of loading it.
        IGuiService guiService = isDedicatedServer
                ? new HeadlessGuiService()
                : new MinecraftGuiService();

        engine.registerService("GuiServiceImpl", guiService);
        ClientLuaBinding.registerBindings(engine, clientService, keyBindService, guiService);

        // 10c. Screen-space shader effects (named camera/overlay effects + custom
        // GLSL post passes). The disk cache lives next to the storage directory:
        // game-scoped on clients, world-scoped on dedicated servers.
        ShaderServiceImpl shaderService =
                new ShaderServiceImpl(datapackService,
                        new File(Platform.getStorage()
                                .getStorageDirectory().getParentFile(), "shader-cache"));
        ShaderLuaBinding.registerBindings(engine, shaderService);

        // 10d. Dear ImGui for advanced Lua-driven UI (config screens, machine
        // panels, debug overlays). Same one-surface-everywhere rule as
        // GuiService: headless on a dedicated server, live on a client.
        ImGuiLuaBinding.registerBindings(engine, new ImGuiServiceImpl());

        // 10b. World-space render service + Client.OnRenderWorld signal (all engines,
        // so client scripts loaded on the runtime engine can require it).
        ILuaValue clientVal = engine.getGlobalEnvironment().rawget("Client");
        if (clientVal != null && clientVal.isTable() && !isDedicatedServer) {
            try {
                Class<?> clazz = MinecraftWorldRenderEventListener.class;
                clazz.getMethod("registerRenderService", ILuaEngine.class, ILuaTable.class).invoke(null, engine, clientVal.asTable());
            } catch (ReflectiveOperationException | LinkageError e) {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "MinecraftWorldRenderEventListener not available: " + e.getMessage());
            }
        }

        // 11. Recipe Manager Table
        ILuaTable recipesTable = engine.createTable();
        RecipesLuaBinding.bind(engine, recipesTable, recipeManager);
        engine.registerService("Recipes", recipesTable);

        // 12. Out-of-tree Java plugins (no fork required).
        // Built-ins above always register first so plugin overrides are explicit.
        try {
            LuaTweakerPluginLoader.loadPlugins(engine);
        } catch (LuaException | IllegalStateException | ServiceConfigurationError
                | LinkageError e) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "[LuaServiceBootstrap] Java plugin loading failed: " + e.getMessage());
        }
    }
}
