package com.bedrock.circuit.model;

import com.bedrock.circuit.CircuitPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dual reflection bridge supporting both BetterModel (v1/v2) and ModelEngine 4.
 * Safely activates Circuit's Blockbench animations (idle, walk, spawn, crawl_low,
 * crawl_crouch, chase, rage_start, rage_run, rage_break, grab, peek, reveal)
 * without hard-requiring either plugin at compile or runtime.
 */
public final class ModelBridge {

    public enum Backend {
        NONE,
        BETTER_MODEL,
        MODEL_ENGINE
    }

    private final CircuitPlugin plugin;
    private Backend backend = Backend.NONE;
    private final Map<UUID, String> lastPlayedAnimation = new ConcurrentHashMap<>();
    private final Map<UUID, Object> betterModelTrackers = new ConcurrentHashMap<>();

    // ModelEngine 4 reflection handles
    private Method meCreateModeledEntity;
    private Method meGetModeledEntity;
    private Method meCreateActiveModel;
    private Method meRemoveModeledEntity;

    // BetterModel reflection handles
    private Class<?> bmClass;
    private Class<?> bmBukkitAdapterClass;
    private Class<?> bmTrackerModifierClass;
    private Method bmModelMethod;
    private Method bmAdaptEntityMethod;
    private Object bmDefaultModifier;

    public ModelBridge(CircuitPlugin plugin) {
        this.plugin = plugin;
        refreshHook();
    }

    public void refreshHook() {
        this.backend = Backend.NONE;
        this.betterModelTrackers.clear();
        this.lastPlayedAnimation.clear();

        if (!plugin.getPluginConfig().useModelEngine) {
            plugin.getLogger().info("Custom model hooks disabled in config.yml.");
            return;
        }

        // 1. Prefer BetterModel if installed (matches AlphaEgonia_v3 resource pack)
        if (Bukkit.getPluginManager().getPlugin("BetterModel") != null && tryHookBetterModel()) {
            this.backend = Backend.BETTER_MODEL;
            plugin.getLogger().info("Hooked into BetterModel successfully (model: "
                    + plugin.getPluginConfig().blueprintId + ").");
            return;
        }

        // 2. Fallback to ModelEngine 4 if installed
        if (Bukkit.getPluginManager().getPlugin("ModelEngine") != null && tryHookModelEngine()) {
            this.backend = Backend.MODEL_ENGINE;
            plugin.getLogger().info("Hooked into ModelEngine successfully (blueprint: "
                    + plugin.getPluginConfig().blueprintId + ").");
            return;
        }

        plugin.getLogger().warning("Neither BetterModel nor ModelEngine was found. "
                + "Install BetterModel (plugins/BetterModel/models/circuit.bbmodel) "
                + "or ModelEngine (plugins/ModelEngine/blueprints/circuit.bbmodel).");
    }

    private boolean tryHookBetterModel() {
        try {
            bmClass = Class.forName("kr.toxicity.model.api.BetterModel");
            bmModelMethod = bmClass.getMethod("model", String.class);
            bmBukkitAdapterClass = Class.forName("kr.toxicity.model.api.bukkit.platform.BukkitAdapter");
            bmAdaptEntityMethod = null;
            for (Method m : bmBukkitAdapterClass.getMethods()) {
                if (m.getName().equals("adapt") && m.getParameterCount() == 1
                        && Entity.class.isAssignableFrom(m.getParameterTypes()[0])) {
                    bmAdaptEntityMethod = m;
                    break;
                }
            }
            if (bmAdaptEntityMethod == null) {
                for (Method m : bmBukkitAdapterClass.getMethods()) {
                    if (m.getName().equals("adapt") && m.getParameterCount() == 1) {
                        bmAdaptEntityMethod = m;
                        break;
                    }
                }
            }
            try {
                bmTrackerModifierClass = Class.forName("kr.toxicity.model.api.tracker.TrackerModifier");
                Field defaultField = bmTrackerModifierClass.getField("DEFAULT");
                bmDefaultModifier = defaultField.get(null);
            } catch (Throwable ignored) {
                bmDefaultModifier = null;
            }
            return bmModelMethod != null && bmAdaptEntityMethod != null;
        } catch (Throwable t) {
            plugin.getLogger().warning("BetterModel detected but API hook failed: " + t.getMessage());
            return false;
        }
    }

    private boolean tryHookModelEngine() {
        try {
            Class<?> apiClass = Class.forName("com.ticxo.modelengine.api.ModelEngineAPI");
            meCreateModeledEntity = apiClass.getMethod("createModeledEntity", Entity.class);
            meGetModeledEntity = apiClass.getMethod("getModeledEntity", UUID.class);
            meCreateActiveModel = apiClass.getMethod("createActiveModel", String.class);
            meRemoveModeledEntity = apiClass.getMethod("removeModeledEntity", UUID.class);
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("ModelEngine detected but API hook failed: " + t.getMessage());
            return false;
        }
    }

    public boolean isEnabled() {
        return backend != Backend.NONE;
    }

    public Backend getBackend() {
        return backend;
    }

    public String getStatusHint() {
        String id = plugin.getPluginConfig().blueprintId;
        return switch (backend) {
            case BETTER_MODEL -> "BetterModel подключён, но модель '" + id
                    + "' не найдена. Положите " + id + ".bbmodel в plugins/BetterModel/models/ и выполните /bm reload.";
            case MODEL_ENGINE -> "ModelEngine подключён, но blueprint '" + id
                    + "' не найден. Положите " + id + ".bbmodel в plugins/ModelEngine/blueprints/ и выполните /meg reload.";
            case NONE -> "Не найден ни BetterModel, ни ModelEngine. Установите один из них и положите "
                    + id + ".bbmodel в папку моделей.";
        };
    }

    /**
     * Attaches the 3D model to an entity or player.
     *
     * @return true ONLY when the 3D model was actually created and attached.
     */
    public boolean attachModel(Entity entity, boolean hideBaseEntity) {
        if (entity == null || backend == Backend.NONE) {
            return false;
        }
        return switch (backend) {
            case BETTER_MODEL -> attachBetterModel(entity, hideBaseEntity);
            case MODEL_ENGINE -> attachModelEngine(entity, hideBaseEntity);
            default -> false;
        };
    }

    private boolean attachBetterModel(Entity entity, boolean hideBaseEntity) {
        try {
            String modelName = plugin.getPluginConfig().blueprintId;
            Object optRenderer = bmModelMethod.invoke(null, modelName);
            if (!(optRenderer instanceof Optional<?> opt) || opt.isEmpty()) {
                plugin.getLogger().warning("BetterModel model '" + modelName + "' not found. "
                        + "Place " + modelName + ".bbmodel in plugins/BetterModel/models/ and run /bm reload.");
                return false;
            }
            Object renderer = opt.get();
            Object baseTarget = bmAdaptEntityMethod.invoke(null, entity);
            if (baseTarget == null) {
                return false;
            }

            Object tracker = null;
            // Try renderer.create(adaptedEntity, TrackerModifier.DEFAULT) or renderer.create(adaptedEntity) or getOrCreate(entity)
            if (bmDefaultModifier != null) {
                for (Method m : renderer.getClass().getMethods()) {
                    if ((m.getName().equals("create") || m.getName().equals("getOrCreate")) && m.getParameterCount() == 2) {
                        try {
                            tracker = m.invoke(renderer, baseTarget, bmDefaultModifier);
                            break;
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
            }
            if (tracker == null) {
                for (Method m : renderer.getClass().getMethods()) {
                    if ((m.getName().equals("create") || m.getName().equals("getOrCreate")) && m.getParameterCount() == 1) {
                        try {
                            tracker = m.invoke(renderer, baseTarget);
                            break;
                        } catch (IllegalArgumentException ignored) {
                            try {
                                tracker = m.invoke(renderer, entity);
                                break;
                            } catch (IllegalArgumentException ignored2) {
                            }
                        }
                    }
                }
            }
            if (tracker == null) {
                plugin.getLogger().warning("BetterModel: could not create EntityTracker for '" + modelName + "'.");
                return false;
            }

            betterModelTrackers.put(entity.getUniqueId(), tracker);
            lastPlayedAnimation.remove(entity.getUniqueId());

            if (hideBaseEntity && entity instanceof LivingEntity le && !(entity instanceof Player)) {
                le.setInvisible(true);
            }
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed to attach BetterModel model: " + t.getMessage());
            return false;
        }
    }

    private boolean attachModelEngine(Entity entity, boolean hideBaseEntity) {
        try {
            String blueprint = plugin.getPluginConfig().blueprintId;
            Object activeModel = meCreateActiveModel.invoke(null, blueprint);
            if (activeModel == null) {
                plugin.getLogger().warning("ModelEngine blueprint '" + blueprint + "' not found. "
                        + "Place " + blueprint + ".bbmodel into plugins/ModelEngine/blueprints/ and reload ModelEngine.");
                return false;
            }
            Object modeledEntity = meCreateModeledEntity.invoke(null, entity);
            if (modeledEntity == null) {
                return false;
            }

            try {
                Method setVisible = modeledEntity.getClass().getMethod("setBaseEntityVisible", boolean.class);
                // Keep base player visible to themselves if needed; ModelEngine hides base entity properly
                setVisible.invoke(modeledEntity, !hideBaseEntity);
            } catch (NoSuchMethodException ignored) {
            }

            boolean added = false;
            for (Method m : modeledEntity.getClass().getMethods()) {
                if (m.getName().equals("addModel") && m.getParameterCount() == 2) {
                    m.invoke(modeledEntity, activeModel, true);
                    added = true;
                    break;
                }
            }
            if (!added) {
                return false;
            }

            if (hideBaseEntity && entity instanceof LivingEntity le && !(entity instanceof Player)) {
                le.setInvisible(true);
            }
            lastPlayedAnimation.remove(entity.getUniqueId());
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed to attach ModelEngine model: " + t.getMessage());
            return false;
        }
    }

    public void playAnimation(Entity entity, String animationName, boolean forceRestart) {
        if (entity == null || animationName == null || backend == Backend.NONE) return;
        UUID uuid = entity.getUniqueId();
        if (!forceRestart && animationName.equals(lastPlayedAnimation.get(uuid))) {
            return;
        }
        switch (backend) {
            case BETTER_MODEL -> playBetterModelAnimation(uuid, animationName, forceRestart);
            case MODEL_ENGINE -> playModelEngineAnimation(uuid, animationName, forceRestart);
            default -> {
            }
        }
    }

    private void playBetterModelAnimation(UUID uuid, String animationName, boolean forceRestart) {
        Object tracker = betterModelTrackers.get(uuid);
        if (tracker == null) return;
        try {
            // Try tracker.animate(String)
            for (Method m : tracker.getClass().getMethods()) {
                if (m.getName().equals("animate") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == String.class) {
                    m.invoke(tracker, animationName);
                    lastPlayedAnimation.put(uuid, animationName);
                    return;
                }
            }
            // Try tracker.playAnimation(String) or similar
            for (Method m : tracker.getClass().getMethods()) {
                if (m.getName().equals("animate") && m.getParameterCount() == 2
                        && m.getParameterTypes()[0] == String.class) {
                    Object modifier = m.getParameterTypes()[1].getName().contains("AnimationModifier")
                            ? tryGetDefaultAnimationModifier(m.getParameterTypes()[1])
                            : null;
                    if (modifier != null) {
                        m.invoke(tracker, animationName, modifier);
                        lastPlayedAnimation.put(uuid, animationName);
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private Object tryGetDefaultAnimationModifier(Class<?> modClass) {
        try {
            return modClass.getField("DEFAULT").get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void playModelEngineAnimation(UUID uuid, String animationName, boolean forceRestart) {
        try {
            Object modeledEntity = meGetModeledEntity.invoke(null, uuid);
            if (modeledEntity == null) return;

            String blueprint = plugin.getPluginConfig().blueprintId;
            Method getModel = null;
            for (Method m : modeledEntity.getClass().getMethods()) {
                if (m.getName().equals("getModel") && m.getParameterCount() == 1) {
                    getModel = m;
                    break;
                }
            }
            if (getModel == null) return;
            Object optOrModel = getModel.invoke(modeledEntity, blueprint);
            if (optOrModel == null) return;

            Object activeModel = optOrModel;
            if (optOrModel instanceof Optional<?> opt) {
                if (opt.isEmpty()) return;
                activeModel = opt.get();
            }

            Method getHandler = activeModel.getClass().getMethod("getAnimationHandler");
            Object handler = getHandler.invoke(activeModel);
            if (handler == null) return;

            for (Method m : handler.getClass().getMethods()) {
                if (m.getName().equals("playAnimation") && m.getParameterCount() == 5) {
                    m.invoke(handler, animationName, 0.15, 0.15, 1.0, forceRestart);
                    lastPlayedAnimation.put(uuid, animationName);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public void detachModel(Entity entity) {
        if (entity == null) return;
        UUID uuid = entity.getUniqueId();
        lastPlayedAnimation.remove(uuid);
        if (backend == Backend.BETTER_MODEL) {
            Object tracker = betterModelTrackers.remove(uuid);
            if (tracker != null) {
                try {
                    Method close = tracker.getClass().getMethod("close");
                    close.invoke(tracker);
                } catch (Throwable ignored) {
                }
            }
        } else if (backend == Backend.MODEL_ENGINE) {
            try {
                meRemoveModeledEntity.invoke(null, uuid);
            } catch (Throwable ignored) {
            }
        }
    }
}
