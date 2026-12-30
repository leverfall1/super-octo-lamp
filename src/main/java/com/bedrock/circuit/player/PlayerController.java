package com.bedrock.circuit.player;

import com.bedrock.circuit.CircuitPlugin;
import com.bedrock.circuit.config.PluginConfig;
import com.bedrock.circuit.entity.CircuitState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.ItemStack;
import com.bedrock.circuit.manager.CircuitManager;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.UUID;

/**
 * State for a player currently transformed into and controlling Circuit.
 */
public final class PlayerController {

    private final CircuitPlugin plugin;
    private final UUID playerId;
    private final float originalWalkSpeed;
    private final GameMode originalGameMode;
    private final boolean originalAllowFlight;
    private final boolean originalCollidable;
    private ItemStack[] originalArmor;
    private boolean fallbackArmorApplied = false;

    private boolean rageActive = false;
    private long rageEndsTick = -1L;
    private long rageCooldownEndsTick = 0L;
    private long staticCooldownEndsTick = 0L;
    private long lastAttackTick = -100L;
    private long lastGrabTick = -200L;

    private UUID grabbedVictimId = null;
    private int grabTicks = 0;

    private CircuitState currentState = CircuitState.IDLE;

    public PlayerController(CircuitPlugin plugin, Player player) {
        this.plugin = plugin;
        this.playerId = player.getUniqueId();
        this.originalWalkSpeed = player.getWalkSpeed();
        this.originalGameMode = player.getGameMode();
        this.originalAllowFlight = player.getAllowFlight();
        this.originalCollidable = player.isCollidable();
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public boolean isRageActive() {
        return rageActive;
    }

    public void onActivate() {
        Player p = plugin.getServer().getPlayer(playerId);
        if (p == null) return;
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setWalkSpeed(0.32f);
        p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, Integer.MAX_VALUE, 0, false, false, false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, Integer.MAX_VALUE, 0, false, false, false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false, false));
        boolean modelAttached = plugin.getModelBridge().attachModel(p, true);
        if (modelAttached) {
            plugin.getModelBridge().playAnimation(p, CircuitState.IDLE.getAnimationName(), true);
        } else {
            originalArmor = p.getInventory().getArmorContents();
            p.getInventory().setHelmet(new ItemStack(Material.WITHER_SKELETON_SKULL));
            p.getInventory().setChestplate(CircuitManager.createBlackLeather(Material.LEATHER_CHESTPLATE));
            p.getInventory().setLeggings(CircuitManager.createBlackLeather(Material.LEATHER_LEGGINGS));
            p.getInventory().setBoots(CircuitManager.createBlackLeather(Material.LEATHER_BOOTS));
            fallbackArmorApplied = true;
            p.sendMessage(Component.text("[Bedrock] " + plugin.getModelBridge().getStatusHint(), NamedTextColor.YELLOW));
        }
        plugin.getSoundManager().playSpawnSounds(p.getLocation());
        p.sendMessage(Component.text("Вы превратились в Circuit!", NamedTextColor.DARK_GRAY));
        p.sendMessage(Component.text("ЛКМ: Удар | ПКМ: Захват | Shift+ПКМ: Ярость | Shift+ЛКМ: Помехи ТВ", NamedTextColor.GRAY));
    }

    public void tick(long currentTick) {
        Player p = plugin.getServer().getPlayer(playerId);
        if (p == null || !p.isOnline()) return;
        PluginConfig cfg = plugin.getPluginConfig();

        p.setFireTicks(0);
        p.setFallDistance(0f);

        // Water & Lava walking
        handleLiquidWalk(p);

        // Automatic crawl through 1-2 block openings
        handleAutoCrawl(p);

        // Active grab animation update
        if (grabbedVictimId != null) {
            handleGrabTick(p, cfg);
            return;
        }

        // End rage if duration expired
        if (rageActive && currentTick >= rageEndsTick) {
            rageActive = false;
            p.setWalkSpeed(0.32f);
            p.sendActionBar(Component.text("Режим ярости окончен.", NamedTextColor.DARK_GRAY));
        }

        // Rage block breaking (3x3) while moving forward
        if (rageActive && cfg.rageBreakBlocks && p.getVelocity().lengthSquared() > 0.008) {
            breakBlocksAhead(p, cfg);
        }

        // Update animation state
        if (rageActive) {
            setState(p, CircuitState.RAGE_RUN, false);
            p.setWalkSpeed(0.45f);
        } else if (isCrawlingLow(p)) {
            setState(p, CircuitState.CRAWL_LOW, false);
        } else if (isCrawlingCrouch(p)) {
            setState(p, CircuitState.CRAWL_CROUCH, false);
        } else if (p.isSprinting()) {
            setState(p, CircuitState.CHASE, false);
        } else if (p.getVelocity().setY(0).lengthSquared() > 0.002) {
            setState(p, CircuitState.WALK, false);
        } else {
            setState(p, CircuitState.IDLE, false);
        }

        // Dark particles if ModelEngine isn't attached
        if (!plugin.getModelBridge().isEnabled() && currentTick % 4 == 0) {
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(10, 10, 10), 1.6f);
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.0, 0), 4, 0.3, 0.7, 0.3, 0, dust);
        }
    }

    public void handleLeftClick(long currentTick) {
        Player p = plugin.getServer().getPlayer(playerId);
        if (p == null) return;
        PluginConfig cfg = plugin.getPluginConfig();

        if (p.isSneaking()) {
            // Shift + LMB: TV static interference (40 blocks, 5s)
            if (currentTick < staticCooldownEndsTick) {
                long left = (staticCooldownEndsTick - currentTick) / 20L + 1;
                p.sendActionBar(Component.text("Помехи перезаряжаются: " + left + "с", NamedTextColor.GRAY));
                return;
            }
            staticCooldownEndsTick = currentTick + cfg.playerStaticCooldownSeconds * 20L;
            double r2 = cfg.playerStaticRadius * cfg.playerStaticRadius;
            for (Player other : p.getWorld().getPlayers()) {
                if (other.getUniqueId().equals(playerId)) continue;
                if (other.getLocation().distanceSquared(p.getLocation()) <= r2) {
                    plugin.getScreenEffects().playTvStatic(other, cfg.playerStaticDurationSeconds);
                }
            }
            plugin.getSoundManager().playWhiteNoise(p.getLocation());
            p.sendActionBar(Component.text("Помехи телевизора активированы!", NamedTextColor.WHITE));
            return;
        }

        // LMB: Melee attack
        if (currentTick - lastAttackTick < cfg.playerAttackCooldownTicks) return;
        lastAttackTick = currentTick;

        Player target = findTargetInFront(p, 4.0);
        if (target == null) return;

        double dmg = rageActive ? cfg.rageDamage : cfg.normalDamage;
        plugin.getCircuitManager().dealArmorIgnoringDamage(target, dmg, p);
        if (target.isDead() || target.getHealth() <= 0) {
            plugin.getSoundManager().playKillSound(target, target.getLocation());
        }
    }

    public void handleRightClick(long currentTick) {
        Player p = plugin.getServer().getPlayer(playerId);
        if (p == null) return;
        PluginConfig cfg = plugin.getPluginConfig();

        if (p.isSneaking()) {
            // Shift + RMB: Rage Mode (CD 240s, duration 40s)
            if (currentTick < rageCooldownEndsTick) {
                long left = (rageCooldownEndsTick - currentTick) / 20L + 1;
                p.sendActionBar(Component.text("Режим ярости перезаряжается: " + left + "с", NamedTextColor.RED));
                return;
            }
            rageCooldownEndsTick = currentTick + cfg.playerRageCooldownSeconds * 20L;
            rageEndsTick = currentTick + cfg.playerRageDurationSeconds * 20L;
            rageActive = true;
            setState(p, CircuitState.RAGE_START, true);
            p.setWalkSpeed(0.45f);

            double r2 = cfg.playerRageEffectRadius * cfg.playerRageEffectRadius;
            for (Player other : p.getWorld().getPlayers()) {
                if (other.getUniqueId().equals(playerId)) continue;
                if (other.getLocation().distanceSquared(p.getLocation()) <= r2) {
                    other.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, cfg.playerRageGlowSeconds * 20, 0, false, false, true));
                    other.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, cfg.playerRageDarknessSeconds * 20, 0, false, false, true));
                    plugin.getScreenEffects().playRagePhrases(other, cfg.playerRageDurationSeconds, cfg.ragePhrases);
                    plugin.getSoundManager().ensureChaseMusic(other, currentTick);
                }
            }
            plugin.getScreenEffects().playRagePhrases(p, cfg.playerRageDurationSeconds, cfg.ragePhrases);
            p.sendActionBar(Component.text("РЕЖИМ ЯРОСТИ АКТИВИРОВАН!", NamedTextColor.DARK_RED));
            return;
        }

        // RMB: Grab and rip head off
        if (grabbedVictimId != null || currentTick - lastGrabTick < cfg.playerGrabCooldownTicks) return;
        Player victim = findTargetInFront(p, 4.0);
        if (victim == null) return;

        lastGrabTick = currentTick;
        grabbedVictimId = victim.getUniqueId();
        grabTicks = 0;
        setState(p, CircuitState.GRAB, true);
    }

    private void handleGrabTick(Player p, PluginConfig cfg) {
        grabTicks++;
        Player victim = plugin.getServer().getPlayer(grabbedVictimId);
        if (victim == null || !victim.isOnline() || victim.isDead()) {
            grabbedVictimId = null;
            return;
        }

        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.001) dir = new Vector(0, 0, 1);
        dir.normalize();
        Location hold = p.getLocation().clone().add(dir.multiply(1.2)).add(0, 0.3, 0);
        Vector toController = p.getEyeLocation().toVector().subtract(hold.clone().add(0, 1.5, 0).toVector());
        hold.setDirection(toController);
        victim.teleport(hold);
        victim.setVelocity(new Vector(0, 0, 0));

        if (grabTicks >= cfg.grabDurationTicks) {
            plugin.getCircuitManager().killIgnoringTotem(victim, p.getLocation());
            grabbedVictimId = null;
            setState(p, rageActive ? CircuitState.RAGE_RUN : CircuitState.IDLE, false);
        }
    }

    private void handleLiquidWalk(Player p) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        Block feet = w.getBlockAt(loc);
        Block below = w.getBlockAt(loc.getBlockX(), loc.getBlockY() - 1, loc.getBlockZ());
        if ((feet.getType() == Material.WATER || feet.getType() == Material.LAVA) && !p.isSneaking()) {
            Vector v = p.getVelocity();
            p.setVelocity(new Vector(v.getX(), 0.12, v.getZ()));
        } else if ((below.getType() == Material.WATER || below.getType() == Material.LAVA)
                && !feet.getType().isSolid() && p.getVelocity().getY() < 0) {
            Vector v = p.getVelocity();
            p.setVelocity(new Vector(v.getX(), 0.02, v.getZ()));
        }
    }

    private void handleAutoCrawl(Player p) {
        if (isCrawlingLow(p)) {
            p.setPose(Pose.SWIMMING);
            p.setSwimming(true);
            // Help push gently into 1-block gap when looking at it
            Vector dir = p.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() > 0.01) {
                dir.normalize();
                Block ahead = p.getLocation().clone().add(dir.multiply(0.8)).getBlock();
                if (!ahead.getType().isSolid()) {
                    Vector curV = p.getVelocity();
                    if (curV.setY(0).lengthSquared() < 0.01) {
                        p.setVelocity(new Vector(dir.getX() * 0.14, curV.getY(), dir.getZ() * 0.14));
                    }
                }
            }
        } else if (isCrawlingCrouch(p)) {
            p.setPose(Pose.SNEAKING);
        }
    }

    private boolean isCrawlingLow(Player p) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.01) return false;
        dir.normalize();
        Location ahead = p.getLocation().clone().add(dir.multiply(0.75));
        World w = ahead.getWorld();
        Block b0 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY(), ahead.getBlockZ());
        Block b1 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY() + 1, ahead.getBlockZ());
        return !b0.getType().isSolid() && b1.getType().isSolid();
    }

    private boolean isCrawlingCrouch(Player p) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.01) return false;
        dir.normalize();
        Location ahead = p.getLocation().clone().add(dir.multiply(0.75));
        World w = ahead.getWorld();
        Block b0 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY(), ahead.getBlockZ());
        Block b1 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY() + 1, ahead.getBlockZ());
        Block b2 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY() + 2, ahead.getBlockZ());
        return !b0.getType().isSolid() && !b1.getType().isSolid() && b2.getType().isSolid();
    }

    private void breakBlocksAhead(Player p, PluginConfig cfg) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.01) return;
        dir.normalize();
        Location center = p.getLocation().clone().add(dir.multiply(1.3));
        World world = center.getWorld();
        int cx = center.getBlockX();
        int cy = p.getLocation().getBlockY();
        int cz = center.getBlockZ();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block block = world.getBlockAt(cx + dx, cy + dy, cz + dz);
                    Material type = block.getType();
                    if (type.isAir() || type == Material.WATER || type == Material.LAVA) continue;
                    if (cfg.rageBreakBlacklist.contains(type)) continue;
                    block.breakNaturally();
                }
            }
        }
    }

    private Player findTargetInFront(Player controller, double range) {
        double r2 = range * range;
        Vector eye = controller.getEyeLocation().toVector();
        Vector dir = controller.getEyeLocation().getDirection().normalize();
        Player best = null;
        double bestDist2 = r2;
        for (Player other : controller.getWorld().getPlayers()) {
            if (other.getUniqueId().equals(playerId) || other.isDead()) continue;
            if (other.getGameMode() == GameMode.SPECTATOR || other.getGameMode() == GameMode.CREATIVE) continue;
            if (plugin.getCircuitManager().isPlayerControlling(other.getUniqueId())) continue;
            double d2 = other.getLocation().distanceSquared(controller.getLocation());
            if (d2 > bestDist2) continue;
            Vector toTarget = other.getEyeLocation().toVector().subtract(eye).normalize();
            if (dir.dot(toTarget) >= 0.45) {
                best = other;
                bestDist2 = d2;
            }
        }
        return best;
    }

    private void setState(Player p, CircuitState newState, boolean force) {
        if (this.currentState != newState || force) {
            this.currentState = newState;
            plugin.getModelBridge().playAnimation(p, newState.getAnimationName(), force);
        }
    }

    public void restore() {
        Player p = plugin.getServer().getPlayer(playerId);
        if (p != null) {
            plugin.getModelBridge().detachModel(p);
            p.setWalkSpeed(originalWalkSpeed);
            p.setAllowFlight(originalAllowFlight);
            p.setCollidable(originalCollidable);
            if (fallbackArmorApplied && originalArmor != null) {
                p.getInventory().setArmorContents(originalArmor);
                fallbackArmorApplied = false;
            }
            p.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
            p.removePotionEffect(PotionEffectType.WATER_BREATHING);
            p.removePotionEffect(PotionEffectType.NIGHT_VISION);
            if (p.isOnline() && p.getGameMode() != originalGameMode) {
                p.setGameMode(originalGameMode);
            }
        }
        plugin.getScreenEffects().cleanup(playerId);
        grabbedVictimId = null;
        rageActive = false;
    }
}
