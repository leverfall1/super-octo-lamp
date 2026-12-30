package com.bedrock.circuit.effects;

import com.bedrock.circuit.CircuitPlugin;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class ScreenEffects {

    private static final Key VHS_FONT = Key.key("circuit", "vhs");
    private static final char[] VHS_FRAMES = {
            '\uE900', '\uE901', '\uE902', '\uE903',
            '\uE904', '\uE905', '\uE906', '\uE907'
    };

    private final CircuitPlugin plugin;
    private final Map<UUID, BukkitTask> activeStaticTasks = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> activePhraseTasks = new ConcurrentHashMap<>();

    public ScreenEffects(CircuitPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Triggers the resource-pack VHS circle/static overlay on the player's screen for durationSeconds.
     */
    public void playTvStatic(Player player, int durationSeconds) {
        if (player == null || !player.isOnline()) return;
        UUID id = player.getUniqueId();
        cancelTask(activeStaticTasks, id);

        int totalTicks = durationSeconds * 20;
        plugin.getSoundManager().playPlayerSound(player, plugin.getPluginConfig().soundWhiteNoise, 1.5f, 1.0f);
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Math.min(totalTicks, 40), 0, false, false, false));

        BukkitTask task = new BukkitRunnable() {
            int elapsed = 0;
            int frameIdx = 0;

            @Override
            public void run() {
                if (!player.isOnline() || elapsed >= totalTicks) {
                    activeStaticTasks.remove(id);
                    cancel();
                    return;
                }
                char glyph = VHS_FRAMES[frameIdx % VHS_FRAMES.length];
                frameIdx++;

                Title title = Title.title(
                        Component.text(String.valueOf(glyph), NamedTextColor.WHITE).font(VHS_FONT),
                        Component.empty(),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(220), Duration.ofMillis(80))
                );
                player.showTitle(title);

                if (elapsed % 20 == 0 && elapsed > 0) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 22, 0, false, false, false));
                }
                elapsed += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);

        activeStaticTasks.put(id, task);
    }

    /**
     * Triggers flickering blood-red horror phrases on the player's screen during rage mode.
     */
    public void playRagePhrases(Player player, int durationSeconds, List<String> phrases) {
        if (player == null || !player.isOnline() || phrases == null || phrases.isEmpty()) return;
        UUID id = player.getUniqueId();
        cancelTask(activePhraseTasks, id);

        int totalTicks = durationSeconds * 20;
        BukkitTask task = new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                if (!player.isOnline() || elapsed >= totalTicks) {
                    activePhraseTasks.remove(id);
                    cancel();
                    return;
                }
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                String phrase = phrases.get(rnd.nextInt(phrases.size()));
                String subPhrase = phrases.get(rnd.nextInt(phrases.size()));

                NamedTextColor mainColor = rnd.nextBoolean() ? NamedTextColor.DARK_RED : NamedTextColor.RED;
                Title title = Title.title(
                        Component.text(phrase, mainColor, TextDecoration.BOLD),
                        Component.text(subPhrase, NamedTextColor.DARK_RED),
                        Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(700), Duration.ofMillis(200))
                );
                player.showTitle(title);
                elapsed += 18;
            }
        }.runTaskTimer(plugin, 0L, 18L);

        activePhraseTasks.put(id, task);
    }

    public void cleanup(UUID playerId) {
        cancelTask(activeStaticTasks, playerId);
        cancelTask(activePhraseTasks, playerId);
    }

    public void cancelAll() {
        for (BukkitTask task : activeStaticTasks.values()) task.cancel();
        for (BukkitTask task : activePhraseTasks.values()) task.cancel();
        activeStaticTasks.clear();
        activePhraseTasks.clear();
    }

    private void cancelTask(Map<UUID, BukkitTask> map, UUID id) {
        BukkitTask existing = map.remove(id);
        if (existing != null) {
            existing.cancel();
        }
    }

    public static void broadcastActionBar(Player source, double radius, Component message) {
        double r2 = radius * radius;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().equals(source.getWorld()) && p.getLocation().distanceSquared(source.getLocation()) <= r2) {
                p.sendActionBar(message);
            }
        }
    }
}
