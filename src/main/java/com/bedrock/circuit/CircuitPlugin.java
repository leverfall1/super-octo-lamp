package com.bedrock.circuit;

import com.bedrock.circuit.command.BedrockCommand;
import com.bedrock.circuit.config.PluginConfig;
import com.bedrock.circuit.effects.ScreenEffects;
import com.bedrock.circuit.effects.SoundManager;
import com.bedrock.circuit.listener.CircuitListener;
import com.bedrock.circuit.manager.CircuitManager;
import com.bedrock.circuit.model.ModelBridge;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class CircuitPlugin extends JavaPlugin {

    private PluginConfig pluginConfig;
    private ModelBridge modelBridge;
    private SoundManager soundManager;
    private ScreenEffects screenEffects;
    private CircuitManager circuitManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.pluginConfig = new PluginConfig(this);
        this.modelBridge = new ModelBridge(this);
        this.soundManager = new SoundManager(this);
        this.screenEffects = new ScreenEffects(this);
        this.circuitManager = new CircuitManager(this);

        PluginCommand cmd = getCommand("bedrock");
        if (cmd != null) {
            BedrockCommand handler = new BedrockCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        getServer().getPluginManager().registerEvents(new CircuitListener(this), this);
        circuitManager.startTicker();

        getLogger().info("CircuitPlugin v" + getDescription().getVersion() + " enabled. ModelEngine hook: " + modelBridge.isEnabled());
    }

    @Override
    public void onDisable() {
        if (circuitManager != null) {
            circuitManager.shutdown();
        }
        if (soundManager != null) {
            soundManager.stopAllMusic();
        }
        if (screenEffects != null) {
            screenEffects.cancelAll();
        }
    }

    public void reloadPlugin() {
        if (circuitManager != null) {
            circuitManager.stopTicker();
        }
        reloadConfig();
        this.pluginConfig = new PluginConfig(this);
        this.modelBridge.refreshHook();
        if (soundManager != null) {
            soundManager.stopAllMusic();
        }
        if (circuitManager != null) {
            circuitManager.startTicker();
        }
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public ModelBridge getModelBridge() {
        return modelBridge;
    }

    public SoundManager getSoundManager() {
        return soundManager;
    }

    public ScreenEffects getScreenEffects() {
        return screenEffects;
    }

    public CircuitManager getCircuitManager() {
        return circuitManager;
    }
}
