package com.bedrock.circuit.entity;

import com.bedrock.circuit.CircuitPlugin;
import com.bedrock.circuit.config.PluginConfig;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * AI controller for a single Circuit monster instance.
 */
public final class CircuitEntity {

    private final CircuitPlugin plugin;
    private final Zombie entity;
    private final UUID entityId;
    private final Location spawnGroundLocation;

    private CircuitState state = CircuitState.SPAWNING;
    private UUID targetId = null;
    private UUID grabbedVictimId = null;

    private boolean rageMode = false;
    private int stateTicks = 0;
    private long lastCatchTick;
    private long lastWhiteNoiseTick = -10000L;
    private long investigateUntilTick = -1L;
    private Location investigatePoint = null;
    private long lastAttackTick = -100L;
    private long nextAmbientCheckTick = 200L;

    // Stuck detection
    private Location lastCheckPos = null;
    private int stuckTicks = 0;

    // Wander target
    private Location wanderTarget = null;
    private int wanderRetargetTicks = 0;

    public CircuitEntity(CircuitPlugin plugin, Zombie entity, Location spawnGroundLocation, long currentTick) {
        this.plugin = plugin;
        this.entity = entity;
        this.entityId = entity.getUniqueId();
        this.spawnGroundLocation = spawnGroundLocation.clone();
        this.lastCatchTick = currentTick;
        this.lastCheckPos = entity.getLocation().clone();
    }

    public UUID getEntityId() {
        return entityId;
    }

    public Zombie getEntity() {
        return entity;
    }

    public CircuitState getState() {
        return state;
    }

    public boolean isRageMode() {
        return rageMode;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public void tick(long currentTick) {
        if (!entity.isValid() || entity.isDead()) {
            return;
        }
        PluginConfig cfg = plugin.getPluginConfig();

        // Keep monster completely immortal & fire-free
        entity.setFireTicks(0);
        entity.setFallDistance(0f);
        entity.setRemainingAir(entity.getMaximumAir());
        entity.setTarget(null); // We handle custom player-only AI

        // Handle spawn emergence animation from underground
        if (state == CircuitState.SPAWNING) {
            handleSpawning(cfg);
            return;
        }

        // Handle active grab / head-rip execution
        if (state == CircuitState.GRAB) {
            handleGrab(cfg, currentTick);
            return;
        }

        // Handle rage transition animation
        if (state == CircuitState.RAGE_START) {
            stateTicks++;
            spawnDarkParticles(entity.getLocation().add(0, 1.2, 0), 6, Color.fromRGB(15, 15, 15));
            if (stateTicks >= cfg.rageStartDurationTicks) {
                setState(CircuitState.RAGE_RUN, true);
            }
            return;
        }

        // Trigger AI rage mode if no player was caught for 10 minutes
        long noCatchTicks = currentTick - lastCatchTick;
        if (!rageMode && noCatchTicks >= cfg.aiRageTriggerSeconds * 20L) {
            enterRageMode();
            return;
        }

        // Validate current target
        Player target = resolveTarget(cfg);

        // If no target, try line-of-sight detection within 15 blocks
        if (target == null) {
            target = findVisiblePlayer(cfg.detectRadius);
            if (target != null) {
                targetId = target.getUniqueId();
            }
        }

        // Rare ambient phrases when not aggroed
        if (target == null && currentTick >= nextAmbientCheckTick) {
            nextAmbientCheckTick = currentTick + 200L;
            if (ThreadLocalRandom.current().nextDouble() < cfg.ambientSoundChance) {
                plugin.getSoundManager().playRandomAmbientSound(entity.getLocation());
            }
        }

        // Whitenoise proximity trigger (within 15 blocks)
        if (target == null && currentTick - lastWhiteNoiseTick >= cfg.whiteNoiseCooldownSeconds * 20L) {
            Player nearby = findNearestSurvivalPlayer(cfg.whiteNoiseRadius);
            if (nearby != null) {
                lastWhiteNoiseTick = currentTick;
                plugin.getSoundManager().playWhiteNoise(entity.getLocation());
                investigatePoint = nearby.getLocation().clone();
                investigateUntilTick = currentTick + cfg.whiteNoiseDurationTicks;
            }
        }

        // Chase logic
        if (target != null) {
            plugin.getSoundManager().ensureChaseMusic(target, currentTick);
            double dist = entity.getLocation().distance(target.getLocation());

            // Check attack range
            if (dist <= 2.4 && currentTick - lastAttackTick >= 16L) {
                lastAttackTick = currentTick;
                performAttack(target, cfg, currentTick);
                return;
            }

            double speed = rageMode ? cfg.rageSpeed : cfg.chaseSpeed;
            boolean moving = moveToward(target.getLocation(), speed, cfg, true);

            if (rageMode && cfg.rageBreakBlocks && isBlockedAhead(target.getLocation())) {
                breakBlocks3x3(target.getLocation(), cfg);
                setState(CircuitState.RAGE_BREAK, false);
            } else {
                updateMovementAnimation(target.getLocation(), true);
            }

            checkStuckAndTeleport(target, cfg, moving);
        } else if (investigatePoint != null && currentTick >= investigateUntilTick) {
            // Walk toward last whitenoise player location
            double dist = entity.getLocation().distance(investigatePoint);
            if (dist <= 2.5 || !investigatePoint.getWorld().equals(entity.getWorld())) {
                investigatePoint = null;
                setState(CircuitState.IDLE, false);
            } else {
                moveToward(investigatePoint, cfg.walkSpeed, cfg, false);
                updateMovementAnimation(investigatePoint, false);
            }
        } else {
            // Roam around gently
            handleWander(cfg);
        }

        // Subtle dark void aura when ModelEngine isn't attached
        if (!plugin.getModelBridge().isEnabled() && currentTick % 4 == 0) {
            spawnDarkParticles(entity.getLocation().add(0, 1.0, 0), 4, Color.fromRGB(10, 10, 10));
        }
    }

    private void handleSpawning(PluginConfig cfg) {
        stateTicks++;
        double progress = Math.min(1.0, (double) stateTicks / cfg.spawnDurationTicks);
        double yOffset = -2.4 * (1.0 - progress);
        Location targetLoc = spawnGroundLocation.clone().add(0, yOffset, 0);
        entity.teleport(targetLoc);
        entity.getWorld().spawnParticle(
                Particle.BLOCK,
                spawnGroundLocation.clone().add(0, 0.2, 0),
                6, 0.4, 0.1, 0.4, 0.05,
                spawnGroundLocation.clone().subtract(0, 0.5, 0).getBlock().getBlockData()
        );
        if (stateTicks >= cfg.spawnDurationTicks) {
            entity.teleport(spawnGroundLocation);
            setState(CircuitState.IDLE, false);
        }
    }

    private void handleGrab(PluginConfig cfg, long currentTick) {
        stateTicks++;
        Player victim = grabbedVictimId != null ? plugin.getServer().getPlayer(grabbedVictimId) : null;
        if (victim == null || !victim.isOnline() || victim.isDead()) {
            grabbedVictimId = null;
            setState(rageMode ? CircuitState.RAGE_RUN : CircuitState.IDLE, false);
            return;
        }

        // Hold victim directly in front of Circuit facing it
        Location faceLoc = entity.getLocation().clone();
        Vector dir = faceLoc.getDirection().setY(0);
        if (dir.lengthSquared() < 0.001) dir = new Vector(0, 0, 1);
        dir.normalize();

        Location holdPos = faceLoc.clone().add(dir.multiply(1.15)).add(0, 0.35, 0);
        Vector toMonster = faceLoc.clone().add(0, 1.5, 0).toVector().subtract(holdPos.clone().add(0, 1.5, 0).toVector());
        holdPos.setDirection(toMonster);
        victim.teleport(holdPos);
        victim.setVelocity(new Vector(0, 0, 0));

        if (stateTicks >= cfg.grabDurationTicks) {
            plugin.getCircuitManager().killIgnoringTotem(victim, entity.getLocation());
            plugin.getSoundManager().stopChaseMusic(victim);
            lastCatchTick = currentTick;
            grabbedVictimId = null;
            targetId = null;
            setState(rageMode ? CircuitState.RAGE_RUN : CircuitState.IDLE, false);
        }
    }

    private void performAttack(Player target, PluginConfig cfg, long currentTick) {
        double grabChance = rageMode ? cfg.rageGrabChance : cfg.normalGrabChance;
        if (ThreadLocalRandom.current().nextDouble() < grabChance) {
            startGrab(target);
            return;
        }

        double damage = rageMode ? cfg.rageDamage : cfg.normalDamage;
        plugin.getCircuitManager().dealArmorIgnoringDamage(target, damage, entity);
        if (target.isDead() || target.getHealth() <= 0) {
            plugin.getSoundManager().playKillSound(target, target.getLocation());
            plugin.getSoundManager().stopChaseMusic(target);
            lastCatchTick = currentTick;
            targetId = null;
            setState(rageMode ? CircuitState.RAGE_RUN : CircuitState.IDLE, false);
        }
    }

    public void startGrab(Player victim) {
        if (victim == null || !victim.isOnline() || victim.isDead()) return;
        this.grabbedVictimId = victim.getUniqueId();
        this.stateTicks = 0;
        setState(CircuitState.GRAB, true);
    }

    public void enterRageMode() {
        if (rageMode) return;
        rageMode = true;
        stateTicks = 0;
        setState(CircuitState.RAGE_START, true);
    }

    private Player resolveTarget(PluginConfig cfg) {
        if (targetId == null) return null;
        Player p = plugin.getServer().getPlayer(targetId);
        if (p == null || !p.isOnline() || p.isDead()
                || (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE)
                || !p.getWorld().equals(entity.getWorld())
                || plugin.getCircuitManager().isPlayerControlling(p.getUniqueId())) {
            plugin.getSoundManager().stopChaseMusic(targetId);
            targetId = null;
            return null;
        }
        double dist = p.getLocation().distance(entity.getLocation());
        if (dist > cfg.chaseRadius) {
            plugin.getSoundManager().stopChaseMusic(p);
            targetId = null;
            return null;
        }
        return p;
    }

    private Player findVisiblePlayer(double radius) {
        double r2 = radius * radius;
        Player best = null;
        double bestDist2 = r2;
        for (Player p : entity.getWorld().getPlayers()) {
            if (p.isDead() || (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE)) {
                continue;
            }
            if (plugin.getCircuitManager().isPlayerControlling(p.getUniqueId())) {
                continue;
            }
            double d2 = p.getLocation().distanceSquared(entity.getLocation());
            if (d2 <= bestDist2 && entity.hasLineOfSight(p)) {
                best = p;
                bestDist2 = d2;
            }
        }
        return best;
    }

    private Player findNearestSurvivalPlayer(double radius) {
        double r2 = radius * radius;
        Player best = null;
        double bestDist2 = r2;
        for (Player p : entity.getWorld().getPlayers()) {
            if (p.isDead() || (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE)) {
                continue;
            }
            if (plugin.getCircuitManager().isPlayerControlling(p.getUniqueId())) {
                continue;
            }
            double d2 = p.getLocation().distanceSquared(entity.getLocation());
            if (d2 <= bestDist2) {
                best = p;
                bestDist2 = d2;
            }
        }
        return best;
    }

    private void handleWander(PluginConfig cfg) {
        wanderRetargetTicks--;
        if (wanderTarget == null || wanderRetargetTicks <= 0
                || !wanderTarget.getWorld().equals(entity.getWorld())
                || entity.getLocation().distanceSquared(wanderTarget) < 2.25) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            double dx = rnd.nextDouble(-12.0, 12.0);
            double dz = rnd.nextDouble(-12.0, 12.0);
            wanderTarget = entity.getLocation().clone().add(dx, 0, dz);
            wanderRetargetTicks = 80 + rnd.nextInt(80);
        }
        moveToward(wanderTarget, cfg.walkSpeed, cfg, false);
        updateMovementAnimation(wanderTarget, false);
    }

    private boolean moveToward(Location dest, double speed, PluginConfig cfg, boolean aggressive) {
        Location cur = entity.getLocation();
        Vector delta = dest.toVector().subtract(cur.toVector());
        delta.setY(0);
        if (delta.lengthSquared() < 0.01) {
            return false;
        }
        Vector dir = delta.clone().normalize();
        Location next = cur.clone().add(dir.clone().multiply(speed));
        next.setDirection(dir);

        World world = cur.getWorld();
        Block feetBlock = world.getBlockAt(next);
        Block belowBlock = world.getBlockAt(next.getBlockX(), next.getBlockY() - 1, next.getBlockZ());

        // Water & lava surface walking
        if (feetBlock.getType() == Material.WATER || feetBlock.getType() == Material.LAVA) {
            next.setY(feetBlock.getY() + 1.0);
        } else if ((belowBlock.getType() == Material.WATER || belowBlock.getType() == Material.LAVA)
                && !feetBlock.getType().isSolid()) {
            next.setY(belowBlock.getY() + 1.0);
        } else if (feetBlock.getType().isSolid()) {
            // Try stepping up 1 block
            Block stepUp = world.getBlockAt(next.getBlockX(), next.getBlockY() + 1, next.getBlockZ());
            if (!stepUp.getType().isSolid()) {
                next.setY(stepUp.getY());
            } else if (aggressive && rageMode && cfg.rageBreakBlocks) {
                breakBlocks3x3(next, cfg);
            } else {
                // Can't move straight
                return false;
            }
        } else {
            // Smooth ground snap downward up to 2 blocks
            for (int dy = 1; dy <= 2; dy++) {
                Block check = world.getBlockAt(next.getBlockX(), next.getBlockY() - dy, next.getBlockZ());
                if (check.getType().isSolid() || check.getType() == Material.WATER || check.getType() == Material.LAVA) {
                    next.setY(check.getY() + 1.0);
                    break;
                }
            }
        }

        entity.teleport(next);
        return true;
    }

    private void updateMovementAnimation(Location dest, boolean chasing) {
        int clearance = detectHeadClearance(dest);
        if (clearance == 1) {
            setState(CircuitState.CRAWL_LOW, false);
        } else if (clearance == 2) {
            setState(CircuitState.CRAWL_CROUCH, false);
        } else if (rageMode) {
            setState(CircuitState.RAGE_RUN, false);
        } else if (chasing) {
            setState(CircuitState.CHASE, false);
        } else {
            setState(CircuitState.WALK, false);
        }
    }

    private int detectHeadClearance(Location dest) {
        Vector dir = dest.toVector().subtract(entity.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 0.01) return 3;
        dir.normalize();
        Location ahead = entity.getLocation().clone().add(dir.multiply(0.9));
        World w = ahead.getWorld();
        Block b0 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY(), ahead.getBlockZ());
        Block b1 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY() + 1, ahead.getBlockZ());
        Block b2 = w.getBlockAt(ahead.getBlockX(), ahead.getBlockY() + 2, ahead.getBlockZ());
        if (!b0.getType().isSolid() && b1.getType().isSolid()) return 1;
        if (!b0.getType().isSolid() && !b1.getType().isSolid() && b2.getType().isSolid()) return 2;
        return 3;
    }

    private boolean isBlockedAhead(Location dest) {
        Vector dir = dest.toVector().subtract(entity.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 0.01) return false;
        dir.normalize();
        Location ahead = entity.getLocation().clone().add(dir.multiply(1.1));
        World w = ahead.getWorld();
        for (int dy = 0; dy <= 2; dy++) {
            if (w.getBlockAt(ahead.getBlockX(), ahead.getBlockY() + dy, ahead.getBlockZ()).getType().isSolid()) {
                return true;
            }
        }
        return false;
    }

    private void breakBlocks3x3(Location targetPos, PluginConfig cfg) {
        Location base = entity.getLocation();
        Vector dir = targetPos.toVector().subtract(base.toVector()).setY(0);
        if (dir.lengthSquared() < 0.01) dir = base.getDirection().setY(0);
        if (dir.lengthSquared() < 0.01) dir = new Vector(0, 0, 1);
        dir.normalize();

        Location center = base.clone().add(dir.multiply(1.2));
        World world = center.getWorld();
        int cx = center.getBlockX();
        int cy = base.getBlockY();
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

    private void checkStuckAndTeleport(Player target, PluginConfig cfg, boolean moved) {
        Location cur = entity.getLocation();
        if (lastCheckPos != null && lastCheckPos.getWorld().equals(cur.getWorld())
                && moved && lastCheckPos.distanceSquared(cur) > 0.08) {
            stuckTicks = 0;
            lastCheckPos = cur.clone();
            return;
        }
        stuckTicks++;
        if (stuckTicks >= cfg.stuckTeleportTicks) {
            stuckTicks = 0;
            teleportNearPlayer(target, cfg);
        }
    }

    private void teleportNearPlayer(Player target, PluginConfig cfg) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        World world = target.getWorld();
        Location pLoc = target.getLocation();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = rnd.nextDouble(0, Math.PI * 2);
            double dist = rnd.nextDouble(cfg.teleportMinDistance, cfg.teleportMaxDistance);
            int x = pLoc.getBlockX() + (int) Math.round(Math.cos(angle) * dist);
            int z = pLoc.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            int y = world.getHighestBlockYAt(x, z) + 1;
            Location candidate = new Location(world, x + 0.5, y, z + 0.5);
            Vector look = pLoc.toVector().subtract(candidate.toVector());
            candidate.setDirection(look);
            if (!candidate.getBlock().getType().isSolid()) {
                entity.teleport(candidate);
                lastCheckPos = candidate.clone();
                setState(CircuitState.PEEK, true);
                return;
            }
        }
    }

    public void setState(CircuitState newState, boolean forceRestart) {
        if (this.state != newState || forceRestart) {
            this.state = newState;
            if (forceRestart) {
                this.stateTicks = 0;
            }
            plugin.getModelBridge().playAnimation(entity, newState.getAnimationName(), forceRestart);
        }
    }

    public void remove() {
        if (targetId != null) {
            plugin.getSoundManager().stopChaseMusic(targetId);
        }
        plugin.getModelBridge().detachModel(entity);
        Entity ent = entity;
        if (ent.isValid()) {
            ent.remove();
        }
    }

    private void spawnDarkParticles(Location loc, int count, Color color) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.8f);
        loc.getWorld().spawnParticle(Particle.DUST, loc, count, 0.35, 0.8, 0.35, 0.0, dust);
    }
}
