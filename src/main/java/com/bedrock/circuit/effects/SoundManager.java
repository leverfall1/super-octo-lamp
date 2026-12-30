package com.bedrock.circuit.effects;

import com.bedrock.circuit.CircuitPlugin;
import com.bedrock.circuit.config.PluginConfig;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class SoundManager {

    private final CircuitPlugin plugin;
    // playerId -> nextAllowedLoopTick
    private final Map<UUID, Long> chaseMusicPlayers = new ConcurrentHashMap<>();

    public SoundManager(CircuitPlugin plugin) {
        this.plugin = plugin;
    }

    public void playWorldSound(Location location, String soundKey, float volume, float pitch, double radius) {
        if (location == null || location.getWorld() == null || soundKey == null || soundKey.isEmpty()) return;
        double r2 = radius * radius;
        for (Player p : location.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(location) <= r2) {
                p.playSound(location, soundKey, SoundCategory.HOSTILE, volume, pitch);
            }
        }
    }

    public void playPlayerSound(Player player, String soundKey, float volume, float pitch) {
        if (player == null || !player.isOnline() || soundKey == null || soundKey.isEmpty()) return;
        player.playSound(player.getLocation(), soundKey, SoundCategory.HOSTILE, volume, pitch);
    }

    public void playSpawnSounds(Location location) {
        PluginConfig cfg = plugin.getPluginConfig();
        playWorldSound(location, cfg.soundHeartbeat, 2.0f, 1.0f, 40.0);
        playWorldSound(location, cfg.soundCurvedSpawn, 2.0f, 1.0f, 40.0);
    }

    public void playRandomAmbientSound(Location location) {
        PluginConfig cfg = plugin.getPluginConfig();
        String key = ThreadLocalRandom.current().nextBoolean() ? cfg.soundRecord1 : cfg.soundRecord1Reversed;
        playWorldSound(location, key, 1.4f, 1.0f, cfg.ambientSoundRadius);
    }

    public void playWhiteNoise(Location location) {
        PluginConfig cfg = plugin.getPluginConfig();
        playWorldSound(location, cfg.soundWhiteNoise, 1.6f, 1.0f, cfg.whiteNoiseRadius);
    }

    public void playKillSound(Player victim, Location location) {
        PluginConfig cfg = plugin.getPluginConfig();
        double roll = ThreadLocalRandom.current().nextDouble();
        if (roll < cfg.killSoundNullChance) {
            playPlayerSound(victim, cfg.soundNullKillsPlayer, 2.0f, 1.0f);
            playWorldSound(location, cfg.soundNullKillsPlayer, 1.2f, 1.0f, 16.0);
        } else if (roll < cfg.killSoundNullChance + cfg.killSoundJumpscareChance) {
            playPlayerSound(victim, cfg.soundCircuitJumpscare, 2.0f, 1.0f);
            playWorldSound(location, cfg.soundCircuitJumpscare, 1.2f, 1.0f, 16.0);
        }
    }

    public void ensureChaseMusic(Player player, long currentTick) {
        if (player == null || !player.isOnline()) return;
        PluginConfig cfg = plugin.getPluginConfig();
        Long nextTick = chaseMusicPlayers.get(player.getUniqueId());
        if (nextTick == null || currentTick >= nextTick) {
            player.stopSound(cfg.soundIntegrityLoop, SoundCategory.RECORDS);
            player.playSound(player.getLocation(), cfg.soundIntegrityLoop, SoundCategory.RECORDS, 1.0f, 1.0f);
            chaseMusicPlayers.put(player.getUniqueId(), currentTick + cfg.chaseLoopTicks);
        }
    }

    public void stopChaseMusic(Player player) {
        if (player == null) return;
        chaseMusicPlayers.remove(player.getUniqueId());
        if (player.isOnline()) {
            player.stopSound(plugin.getPluginConfig().soundIntegrityLoop, SoundCategory.RECORDS);
        }
    }

    public void stopChaseMusic(UUID playerId) {
        chaseMusicPlayers.remove(playerId);
        Player p = plugin.getServer().getPlayer(playerId);
        if (p != null && p.isOnline()) {
            p.stopSound(plugin.getPluginConfig().soundIntegrityLoop, SoundCategory.RECORDS);
        }
    }

    public void stopAllMusic() {
        String loop = plugin.getPluginConfig().soundIntegrityLoop;
        for (UUID id : chaseMusicPlayers.keySet()) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null && p.isOnline()) {
                p.stopSound(loop, SoundCategory.RECORDS);
            }
        }
        chaseMusicPlayers.clear();
    }
}
