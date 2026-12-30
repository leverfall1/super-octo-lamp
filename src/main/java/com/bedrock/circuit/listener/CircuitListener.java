package com.bedrock.circuit.listener;

import com.bedrock.circuit.CircuitPlugin;
import com.bedrock.circuit.manager.CircuitManager;
import com.bedrock.circuit.player.PlayerController;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class CircuitListener implements Listener {

    private final CircuitPlugin plugin;

    public CircuitListener(CircuitPlugin plugin) {
        this.plugin = plugin;
    }

    private CircuitManager manager() {
        return plugin.getCircuitManager();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDamage(EntityDamageEvent event) {
        if (manager().isCircuitEntity(event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof Player p && manager().isPlayerControlling(p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCombust(EntityCombustEvent event) {
        if (manager().isCircuitEntity(event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof Player p && manager().isPlayerControlling(p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTarget(EntityTargetEvent event) {
        if (manager().isCircuitEntity(event.getEntity())) {
            // Never aggro mobs; custom AI handles player targeting exclusively
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTotemResurrect(EntityResurrectEvent event) {
        if (event.getEntity() instanceof Player p && manager().isTotemBypassed(p.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        PlayerController controller = manager().getController(p.getUniqueId());
        if (controller == null) return;

        Action action = event.getAction();
        long tick = manager().getCurrentTick();
        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            controller.handleLeftClick(tick);
            event.setCancelled(true);
        } else if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            controller.handleRightClick(tick);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        Player p = event.getPlayer();
        PlayerController controller = manager().getController(p.getUniqueId());
        if (controller == null) return;

        controller.handleRightClick(manager().getCurrentTick());
        event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        plugin.getSoundManager().stopChaseMusic(p);
        plugin.getScreenEffects().cleanup(p.getUniqueId());
        if (manager().isPlayerControlling(p.getUniqueId())) {
            manager().handlePlayerQuit(p.getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        manager().handlePlayerQuit(event.getPlayer().getUniqueId());
    }
}
