package com.bedrock.circuit.command;

import com.bedrock.circuit.CircuitPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BedrockCommand implements CommandExecutor, TabCompleter {

    private final CircuitPlugin plugin;

    public BedrockCommand(CircuitPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bedrock.admin")) {
            sender.sendMessage(Component.text("У вас нет прав на эту команду.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        String mobName = plugin.getPluginConfig().mobName;

        switch (sub) {
            case "reload" -> {
                plugin.reloadPlugin();
                sender.sendMessage(Component.text("[Bedrock] Плагин успешно перезагружен.", NamedTextColor.GREEN));
            }
            case "spawn" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Команда доступна только игроку.", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2 || !args[1].equalsIgnoreCase(mobName)) {
                    sender.sendMessage(Component.text("Укажите имя моба: " + mobName, NamedTextColor.YELLOW));
                    return true;
                }
                plugin.getCircuitManager().spawnCircuit(player.getLocation(), player);
                sender.sendMessage(Component.text("[Bedrock] Монстр " + mobName + " заспавнен!", NamedTextColor.DARK_GRAY));
            }
            case "use" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Команда доступна только игроку.", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2 || !args[1].equalsIgnoreCase(mobName)) {
                    sender.sendMessage(Component.text("Укажите имя моба: " + mobName, NamedTextColor.YELLOW));
                    return true;
                }
                boolean active = plugin.getCircuitManager().togglePlayerControl(player);
                if (!active) {
                    sender.sendMessage(Component.text("[Bedrock] Вы вышли из формы " + mobName + ".", NamedTextColor.GRAY));
                }
            }
            case "kill" -> {
                if (args.length < 2 || !args[1].equalsIgnoreCase(mobName)) {
                    sender.sendMessage(Component.text("Укажите имя моба: " + mobName, NamedTextColor.YELLOW));
                    return true;
                }
                int count = plugin.getCircuitManager().killAll(true);
                sender.sendMessage(Component.text("[Bedrock] Уничтожено сущностей (" + mobName + "): " + count, NamedTextColor.RED));
            }
            default -> sendUsage(sender);
        }
        return true;
    }

    private void sendUsage(CommandSender sender) {
        String mob = plugin.getPluginConfig().mobName;
        sender.sendMessage(Component.text("Использование:", NamedTextColor.GRAY));
        sender.sendMessage(Component.text(" /bedrock reload", NamedTextColor.WHITE));
        sender.sendMessage(Component.text(" /bedrock spawn " + mob, NamedTextColor.WHITE));
        sender.sendMessage(Component.text(" /bedrock use " + mob, NamedTextColor.WHITE));
        sender.sendMessage(Component.text(" /bedrock kill " + mob, NamedTextColor.WHITE));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("bedrock.admin")) return List.of();
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("reload", "spawn", "use", "kill")) {
                if (s.startsWith(prefix)) result.add(s);
            }
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            String mob = plugin.getPluginConfig().mobName;
            if (mob.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                result.add(mob);
            }
        }
        return result;
    }
}
