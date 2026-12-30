package com.bedrock.circuit.config;

import com.bedrock.circuit.CircuitPlugin;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class PluginConfig {

    public final String blueprintId;
    public final boolean useModelEngine;

    public final String mobName;
    public final double detectRadius;
    public final double chaseRadius;
    public final double walkSpeed;
    public final double chaseSpeed;
    public final double rageSpeed;

    public final double normalDamage;
    public final double rageDamage;
    public final double normalGrabChance;
    public final double rageGrabChance;

    public final int spawnDurationTicks;
    public final int grabDurationTicks;
    public final int rageStartDurationTicks;

    public final int aiRageTriggerSeconds;
    public final int stuckTeleportTicks;
    public final double teleportMinDistance;
    public final double teleportMaxDistance;

    public final double ambientSoundRadius;
    public final double ambientSoundChance;

    public final double whiteNoiseRadius;
    public final int whiteNoiseCooldownSeconds;
    public final int whiteNoiseDurationTicks;

    public final double killSoundNullChance;
    public final double killSoundJumpscareChance;

    public final boolean rageBreakBlocks;
    public final Set<Material> rageBreakBlacklist;

    public final int playerRageCooldownSeconds;
    public final int playerRageDurationSeconds;
    public final double playerRageEffectRadius;
    public final int playerRageGlowSeconds;
    public final int playerRageDarknessSeconds;

    public final int playerStaticCooldownSeconds;
    public final int playerStaticDurationSeconds;
    public final double playerStaticRadius;

    public final int playerAttackCooldownTicks;
    public final int playerGrabCooldownTicks;
    public final List<String> ragePhrases;

    public final String soundHeartbeat;
    public final String soundCurvedSpawn;
    public final String soundIntegrityLoop;
    public final String soundRecord1;
    public final String soundRecord1Reversed;
    public final String soundWhiteNoise;
    public final String soundNullKillsPlayer;
    public final String soundCircuitJumpscare;
    public final int chaseLoopTicks;

    public PluginConfig(CircuitPlugin plugin) {
        FileConfiguration c = plugin.getConfig();

        this.blueprintId = c.getString("model.blueprint-id", "circuit");
        this.useModelEngine = c.getBoolean("model.use-model-engine", true);

        this.mobName = c.getString("mob.name", "circuit").toLowerCase();
        this.detectRadius = c.getDouble("mob.detect-radius", 15.0);
        this.chaseRadius = c.getDouble("mob.chase-radius", 70.0);
        this.walkSpeed = c.getDouble("mob.walk-speed", 0.23);
        this.chaseSpeed = c.getDouble("mob.chase-speed", 0.42);
        this.rageSpeed = c.getDouble("mob.rage-speed", 0.56);

        this.normalDamage = c.getDouble("mob.normal-damage", 6.0);
        this.rageDamage = c.getDouble("mob.rage-damage", 10.0);
        this.normalGrabChance = c.getDouble("mob.normal-grab-chance", 0.05);
        this.rageGrabChance = c.getDouble("mob.rage-grab-chance", 0.20);

        this.spawnDurationTicks = Math.max(10, c.getInt("mob.spawn-duration-ticks", 72));
        this.grabDurationTicks = Math.max(20, c.getInt("mob.grab-duration-ticks", 88));
        this.rageStartDurationTicks = Math.max(20, c.getInt("mob.rage-start-duration-ticks", 92));

        this.aiRageTriggerSeconds = Math.max(10, c.getInt("mob.ai-rage-trigger-seconds", 600));
        this.stuckTeleportTicks = Math.max(20, c.getInt("mob.stuck-teleport-ticks", 60));
        this.teleportMinDistance = c.getDouble("mob.teleport-min-distance", 7.0);
        this.teleportMaxDistance = c.getDouble("mob.teleport-max-distance", 8.0);

        this.ambientSoundRadius = c.getDouble("mob.ambient-sound-radius", 30.0);
        this.ambientSoundChance = c.getDouble("mob.ambient-sound-chance", 0.04);

        this.whiteNoiseRadius = c.getDouble("mob.whitenoise-radius", 15.0);
        this.whiteNoiseCooldownSeconds = Math.max(5, c.getInt("mob.whitenoise-cooldown-seconds", 25));
        this.whiteNoiseDurationTicks = Math.max(10, c.getInt("mob.whitenoise-duration-ticks", 60));

        this.killSoundNullChance = c.getDouble("mob.kill-sound-null-chance", 0.50);
        this.killSoundJumpscareChance = c.getDouble("mob.kill-sound-jumpscare-chance", 0.30);

        this.rageBreakBlocks = c.getBoolean("mob.rage-break-blocks", true);
        this.rageBreakBlacklist = EnumSet.noneOf(Material.class);
        for (String name : c.getStringList("mob.rage-break-blacklist")) {
            Material mat = Material.matchMaterial(name);
            if (mat != null) {
                this.rageBreakBlacklist.add(mat);
            }
        }

        this.playerRageCooldownSeconds = Math.max(1, c.getInt("player-control.rage-cooldown-seconds", 240));
        this.playerRageDurationSeconds = Math.max(5, c.getInt("player-control.rage-duration-seconds", 40));
        this.playerRageEffectRadius = c.getDouble("player-control.rage-effect-radius", 40.0);
        this.playerRageGlowSeconds = Math.max(1, c.getInt("player-control.rage-glow-seconds", 5));
        this.playerRageDarknessSeconds = Math.max(1, c.getInt("player-control.rage-darkness-seconds", 40));

        this.playerStaticCooldownSeconds = Math.max(1, c.getInt("player-control.static-cooldown-seconds", 15));
        this.playerStaticDurationSeconds = Math.max(1, c.getInt("player-control.static-duration-seconds", 5));
        this.playerStaticRadius = c.getDouble("player-control.static-radius", 40.0);

        this.playerAttackCooldownTicks = Math.max(5, c.getInt("player-control.attack-cooldown-ticks", 14));
        this.playerGrabCooldownTicks = Math.max(20, c.getInt("player-control.grab-cooldown-ticks", 100));

        List<String> phrases = c.getStringList("player-control.rage-phrases");
        if (phrases.isEmpty()) {
            this.ragePhrases = List.of("get out", "errorPlayer702", "1/2/2", "bedrock.zip", "ACTIVE:true");
        } else {
            this.ragePhrases = List.copyOf(phrases);
        }

        this.soundHeartbeat = c.getString("sounds.heartbeat", "circuit:heartbeat");
        this.soundCurvedSpawn = c.getString("sounds.curvedspawn", "circuit:curvedspawn");
        this.soundIntegrityLoop = c.getString("sounds.integrityphase3loop", "circuit:integrityphase3loop");
        this.soundRecord1 = c.getString("sounds.record1", "circuit:record1");
        this.soundRecord1Reversed = c.getString("sounds.record1_reversed", "circuit:record1_reversed");
        this.soundWhiteNoise = c.getString("sounds.whitenoise", "circuit:whitenoise");
        this.soundNullKillsPlayer = c.getString("sounds.nullkillspkayer", "circuit:nullkillspkayer");
        this.soundCircuitJumpscare = c.getString("sounds.circuit_jumpscare", "circuit:circuit_jumpscare");
        this.chaseLoopTicks = Math.max(40, c.getInt("sounds.chase-loop-ticks", 600));
    }
}
