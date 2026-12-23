package de.wrathsmp.herzen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class WrathSMPHerzen extends JavaPlugin implements Listener {
    private static final String RED_GLYPH = "\uE000";
    private static final String PURPLE_GLYPH = "\uE001";
    private final Map<UUID, Integer> redHearts = new HashMap<>();
    private final Map<UUID, Integer> playerKills = new HashMap<>();
    private final Set<UUID> purpleOwners = new HashSet<>();
    private final Map<UUID, String> lastNames = new HashMap<>();
    private File dataFile;
    private YamlConfiguration data;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadData();
        getServer().getPluginManager().registerEvents(this, this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            initializePlayer(player);
            updateDisplay(player);
            sendPack(player);
        }
        getLogger().info("WrathSMPHerzen wurde aktiviert.");
    }

    @Override
    public void onDisable() {
        saveData();
    }

    private void loadData() {
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        dataFile = new File(getDataFolder(), "players.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection section = data.getConfigurationSection("players");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                redHearts.put(uuid, section.getInt(key + ".red", getConfig().getInt("starting-red-hearts", 2)));
                playerKills.put(uuid, section.getInt(key + ".kills", 0));
                if (section.getBoolean(key + ".purple", false)) purpleOwners.add(uuid);
                String name = section.getString(key + ".name");
                if (name != null) lastNames.put(uuid, name);
            } catch (IllegalArgumentException ignored) {
                getLogger().warning("Ungültige UUID in players.yml: " + key);
            }
        }
    }

    private void saveData() {
        if (data == null) return;
        data.set("players", null);
        Set<UUID> all = new HashSet<>();
        all.addAll(redHearts.keySet());
        all.addAll(playerKills.keySet());
        all.addAll(purpleOwners);
        for (UUID uuid : all) {
            String path = "players." + uuid;
            data.set(path + ".red", redHearts.getOrDefault(uuid, getConfig().getInt("starting-red-hearts", 2)));
            data.set(path + ".kills", playerKills.getOrDefault(uuid, 0));
            data.set(path + ".purple", purpleOwners.contains(uuid));
            if (lastNames.containsKey(uuid)) data.set(path + ".name", lastNames.get(uuid));
        }
        try { data.save(dataFile); }
        catch (IOException ex) { getLogger().severe("Spielerdaten konnten nicht gespeichert werden: " + ex.getMessage()); }
    }

    private void initializePlayer(Player player) {
        redHearts.putIfAbsent(player.getUniqueId(), getConfig().getInt("starting-red-hearts", 2));
        playerKills.putIfAbsent(player.getUniqueId(), 0);
        lastNames.put(player.getUniqueId(), player.getName());
        saveData();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        initializePlayer(player);
        updateDisplay(player);
        sendPack(player);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        UUID victimId = victim.getUniqueId();
        if (killer == null || killer.getUniqueId().equals(victimId)) {
            if (purpleOwners.remove(victimId)) victim.sendMessage(color(message("purple-lost")));
            updateDisplay(victim);
            saveData();
            return;
        }

        UUID killerId = killer.getUniqueId();
        initializePlayer(killer);
        int kills = playerKills.merge(killerId, 1, Integer::sum);

        if (purpleOwners.contains(victimId)) {
            purpleOwners.remove(victimId);
            victim.sendMessage(color(message("purple-lost")));
            if (!purpleOwners.contains(killerId)) {
                purpleOwners.add(killerId);
                int hearts = Math.max(0, redHearts.getOrDefault(killerId, 2) - 1);
                redHearts.put(killerId, hearts);
                killer.sendMessage(color(message("purple-stolen").replace("%player%", victim.getName())));
                if (hearts <= 0) permanentlyBan(killer);
            }
        } else if (!purpleOwners.contains(killerId) && isSpecialFriendKill(killer, victim)) {
            grantPurple(killer);
        }

        if (!purpleOwners.contains(killerId) && kills > getConfig().getInt("purple-heart-kill-threshold", 1000)) {
            grantPurple(killer);
        }

        updateDisplay(victim);
        updateDisplay(killer);
        saveData();
    }

    private boolean isSpecialFriendKill(Player killer, Player victim) {
        for (List<?> pair : getConfig().getMapList("special-friends").stream()
                .map(map -> (List<?>) map.get("players")).filter(Objects::nonNull).toList()) {
            if (pair.size() >= 2) {
                String a = String.valueOf(pair.get(0));
                String b = String.valueOf(pair.get(1));
                if ((a.equalsIgnoreCase(killer.getName()) && b.equalsIgnoreCase(victim.getName()))
                        || (b.equalsIgnoreCase(killer.getName()) && a.equalsIgnoreCase(victim.getName()))) return true;
            }
        }
        for (Object raw : getConfig().getList("special-friends", List.of())) {
            if (raw instanceof List<?> pair && pair.size() >= 2) {
                String a = String.valueOf(pair.get(0));
                String b = String.valueOf(pair.get(1));
                if ((a.equalsIgnoreCase(killer.getName()) && b.equalsIgnoreCase(victim.getName()))
                        || (b.equalsIgnoreCase(killer.getName()) && a.equalsIgnoreCase(victim.getName()))) return true;
            }
        }
        return false;
    }

    private void grantPurple(Player player) {
        if (!purpleOwners.add(player.getUniqueId())) return;
        String soundName = getConfig().getString("purple-heart-sound", "UI_TOAST_CHALLENGE_COMPLETE");
        try { player.playSound(player.getLocation(), Sound.valueOf(soundName.toUpperCase(Locale.ROOT)), 1.0f, 1.0f); }
        catch (IllegalArgumentException ex) { player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f); }
        player.sendMessage(color(message("purple-received")));
        updateDisplay(player);
        saveData();
    }

    private void permanentlyBan(Player player) {
        Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(),
                "Du hast beide roten Herzen verloren.", null, "WrathSMPHerzen");
        player.kick(Component.text("Du hast beide roten Herzen verloren. Permanent gebannt.", NamedTextColor.RED));
        getLogger().info(player.getName() + " wurde permanent gebannt (0 rote Herzen).");
    }

    private void updateDisplay(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = "wsh_" + player.getUniqueId().toString().replace("-", "").substring(0, 12);
        Team team = board.getTeam(teamName);
        if (team == null) team = board.registerNewTeam(teamName);
        if (!team.hasEntry(player.getName())) {
            for (String entry : new HashSet<>(team.getEntries())) team.removeEntry(entry);
            team.addEntry(player.getName());
        }
        team.prefix(Component.text(RED_GLYPH));
        String suffix = RED_GLYPH + (purpleOwners.contains(player.getUniqueId()) ? PURPLE_GLYPH : "");
        team.suffix(Component.text(suffix));
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
    }

    private void sendPack(Player player) {
        String url = getConfig().getString("resource-pack-url", "").trim();
        if (!url.isEmpty()) player.setResourcePack(url);
    }

    private String message(String key) { return getConfig().getString("messages." + key, "&c" + key); }
    private Component color(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(
                getConfig().getString("messages.prefix", "&8[&cWrathSMP&8] ") + text);
    }

    private boolean hasPermission(CommandSender sender) {
        if (sender.hasPermission("wrathsmp.herzen.admin")) return true;
        sender.sendMessage(color(message("no-permission")));
        return false;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!hasPermission(sender)) return true;
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "heart" -> handleHeart(sender, args);
            case "purpleheart" -> handlePurple(sender, args);
            case "unban" -> handleUnban(sender, args);
            default -> { return false; }
        }
        return true;
    }

    private void handleHeart(CommandSender sender, String[] args) {
        if (args.length < 3) { sender.sendMessage(color("&cVerwendung: /heart <set|give|remove> <spieler> <anzahl>")); return; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (!target.hasPlayedBefore() && !target.isOnline()) { sender.sendMessage(color(message("player-not-found"))); return; }
        int amount;
        try { amount = Integer.parseInt(args[2]); if (amount < 0) throw new NumberFormatException(); }
        catch (NumberFormatException ex) { sender.sendMessage(color("&cDie Anzahl muss eine positive Zahl oder 0 sein.")); return; }
        UUID id = target.getUniqueId();
        int current = redHearts.getOrDefault(id, getConfig().getInt("starting-red-hearts", 2));
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> redHearts.put(id, amount);
            case "give" -> redHearts.put(id, current + amount);
            case "remove" -> redHearts.put(id, Math.max(0, current - amount));
            default -> { sender.sendMessage(color("&cVerwendung: /heart <set|give|remove> <spieler> <anzahl>")); return; }
        }
        String name = target.getName() == null ? args[1] : target.getName();
        lastNames.put(id, name);
        if (redHearts.get(id) <= 0 && target.isOnline()) permanentlyBan(target.getPlayer());
        if (target.isOnline()) updateDisplay(target.getPlayer());
        saveData();
        sender.sendMessage(color(message("hearts-changed").replace("%player%", name).replace("%amount%", String.valueOf(redHearts.get(id)))));
    }

    private void handlePurple(CommandSender sender, String[] args) {
        if (args.length != 2 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage(color("&cVerwendung: /purpleheart give <spieler>")); return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { sender.sendMessage(color(message("player-not-found"))); return; }
        grantPurple(target);
    }

    private void handleUnban(CommandSender sender, String[] args) {
        if (args.length != 1) { sender.sendMessage(color("&cVerwendung: /unban <spieler|all>")); return; }
        if (args[0].equalsIgnoreCase("all")) {
            for (String name : new HashSet<>(Bukkit.getBanList(BanList.Type.NAME).getBanEntries().stream()
                    .map(entry -> entry.getTarget()).toList())) {
                Bukkit.getBanList(BanList.Type.NAME).pardon(name);
                OfflinePlayer player = Bukkit.getOfflinePlayer(name);
                redHearts.put(player.getUniqueId(), getConfig().getInt("starting-red-hearts", 2));
                playerKills.putIfAbsent(player.getUniqueId(), 0);
                purpleOwners.remove(player.getUniqueId());
            }
            saveData();
            sender.sendMessage(color(message("all-unbanned")));
            return;
        }
        Bukkit.getBanList(BanList.Type.NAME).pardon(args[0]);
        OfflinePlayer player = Bukkit.getOfflinePlayer(args[0]);
        redHearts.put(player.getUniqueId(), getConfig().getInt("starting-red-hearts", 2));
        playerKills.putIfAbsent(player.getUniqueId(), 0);
        purpleOwners.remove(player.getUniqueId());
        if (player.isOnline()) updateDisplay(player.getPlayer());
        saveData();
        sender.sendMessage(color(message("unbanned").replace("%player%", args[0])));
    }
}