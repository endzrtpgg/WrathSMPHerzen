package de.wrathsmp.herzen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class WrathSMPHerzen extends JavaPlugin implements Listener {
    private static final String RED_GLYPH = "\uE000";
    private static final String PURPLE_GLYPH = "\uE001";
    private static final String GRAY_GLYPH = "\uE002";
    private final Map<UUID, Integer> redHearts = new HashMap<>();
    private final Map<UUID, Integer> playerKills = new HashMap<>();
    private final Set<UUID> purpleOwners = new HashSet<>();
    private final Map<UUID, String> lastNames = new HashMap<>();
    private File dataFile;
    private YamlConfiguration data;

    @Override public void onEnable() {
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

    @Override public void onDisable() { saveData(); }

    private void loadData() {
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        dataFile = new File(getDataFolder(), "players.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        var section = data.getConfigurationSection("players");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                redHearts.put(id, data.getInt("players." + key + ".red", 2));
                playerKills.put(id, data.getInt("players." + key + ".kills", 0));
                if (data.getBoolean("players." + key + ".purple", false)) purpleOwners.add(id);
                String name = data.getString("players." + key + ".name");
                if (name != null) lastNames.put(id, name);
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Ungültige UUID in players.yml: " + key);
            }
        }
    }

    private void saveData() {
        if (data == null) return;
        data.set("players", null);
        Set<UUID> ids = new HashSet<>();
        ids.addAll(redHearts.keySet());
        ids.addAll(playerKills.keySet());
        ids.addAll(purpleOwners);
        for (UUID id : ids) {
            String path = "players." + id;
            data.set(path + ".red", redHearts.getOrDefault(id, getConfig().getInt("starting-red-hearts", 2)));
            data.set(path + ".kills", playerKills.getOrDefault(id, 0));
            data.set(path + ".purple", purpleOwners.contains(id));
            if (lastNames.containsKey(id)) data.set(path + ".name", lastNames.get(id));
        }
        try { data.save(dataFile); }
        catch (IOException ex) { getLogger().severe("Speichern fehlgeschlagen: " + ex.getMessage()); }
    }

    private void initializePlayer(Player player) {
        UUID id = player.getUniqueId();
        redHearts.putIfAbsent(id, getConfig().getInt("starting-red-hearts", 2));
        playerKills.putIfAbsent(id, 0);
        lastNames.put(id, player.getName());
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        initializePlayer(player);
        updateDisplay(player);
        sendPack(player);
        saveData();
    }

    @EventHandler public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        UUID victimId = victim.getUniqueId();

        // A purple heart occupies one heart slot. Losing it removes that slot;
        // it is never transferred to the killer.
        boolean lostPurple = purpleOwners.remove(victimId);
        int victimHearts = Math.max(0, redHearts.getOrDefault(victimId, 2) - 1);
        redHearts.put(victimId, victimHearts);

        if (lostPurple) {
            victim.sendMessage(color(message("purple-lost")));
        }

        if (killer != null && !killer.getUniqueId().equals(victimId)) {
            initializePlayer(killer);
            UUID killerId = killer.getUniqueId();

            // Wer einen Spieler mit lila Herz tötet, verliert selbst ein rotes Herz.
            if (lostPurple) {
                int killerHearts = Math.max(0, redHearts.getOrDefault(killerId, 2) - 1);
                redHearts.put(killerId, killerHearts);
                killer.sendMessage(color("&cDu hast einen Spieler mit lila Herz getötet und dadurch ein Herz verloren."));
                if (killerHearts == 0) permanentlyBan(killer.getName());
            }

            int kills = playerKills.merge(killerId, 1, Integer::sum);

            if (!purpleOwners.contains(killerId) && isSpecialFriendKill(killer, victim)) {
                grantPurple(killer);
            }
            if (!purpleOwners.contains(killerId)
                    && kills > getConfig().getInt("purple-heart-kill-threshold", 1000)) {
                grantPurple(killer);
            }
            updateDisplay(killer);
        }

        updateDisplay(victim);
        if (victimHearts == 0) permanentlyBan(victim.getName());
        saveData();
    }

    @EventHandler public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        // Refresh after the client has completed the respawn transition.
        Bukkit.getScheduler().runTask(this, () -> updateDisplay(player));
    }

    private boolean isSpecialFriendKill(Player killer, Player victim) {
        for (Object raw : getConfig().getList("special-friends", List.of())) {
            if (raw instanceof List<?> pair && pair.size() >= 2) {
                String first = String.valueOf(pair.get(0));
                String second = String.valueOf(pair.get(1));
                if ((first.equalsIgnoreCase(killer.getName()) && second.equalsIgnoreCase(victim.getName()))
                        || (second.equalsIgnoreCase(killer.getName()) && first.equalsIgnoreCase(victim.getName()))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void grantPurple(Player player) {
        if (!purpleOwners.add(player.getUniqueId())) return;
        String sound = getConfig().getString("purple-heart-sound", "UI_TOAST_CHALLENGE_COMPLETE");
        try {
            player.playSound(player.getLocation(), Sound.valueOf(sound.toUpperCase(Locale.ROOT)), 1f, 1f);
        } catch (IllegalArgumentException ex) {
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        player.sendMessage(color(message("purple-received")));
        updateDisplay(player);
        saveData();
    }

    private void permanentlyBan(String playerName) {
        Bukkit.getBanList(BanList.Type.NAME).addBan(
                playerName, "Du hast beide roten Herzen verloren.", null, "WrathSMPHerzen");
        Player online = Bukkit.getPlayerExact(playerName);
        if (online != null) online.kick(Component.text(
                "Du hast beide roten Herzen verloren. Permanent gebannt.", NamedTextColor.RED));
        getLogger().info(playerName + " wurde permanent gebannt (0 rote Herzen).");
    }

    private void updateDisplay(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = "wsh_" + player.getUniqueId().toString().replace("-", "").substring(0, 12);
        Team team = board.getTeam(teamName);
        if (team == null) team = board.registerNewTeam(teamName);
        if (!team.hasEntry(player.getName())) team.addEntry(player.getName());
        int hearts = Math.max(0, redHearts.getOrDefault(player.getUniqueId(), 2));
        boolean purple = purpleOwners.contains(player.getUniqueId());
        String left = hearts >= 1 ? (purple ? PURPLE_GLYPH : RED_GLYPH) : GRAY_GLYPH;
        String right = hearts >= 2 ? (purple ? PURPLE_GLYPH : RED_GLYPH) : GRAY_GLYPH;
        // Spaces are intentional: icon, space, player name, space, icon.
        team.prefix(Component.text(left + " "));
        team.suffix(Component.text(" " + right));
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
    }

    private void sendPack(Player player) {
        String url = getConfig().getString("resource-pack-url", "").trim();
        if (!url.isEmpty()) {
            // required=true: Spieler müssen das Resourcepack annehmen,
            // andernfalls trennt Minecraft die Verbindung zum Server.
            player.setResourcePack(
                    url,
                    (byte[]) null,
                    Component.text("Dieses Resourcepack wird für WrathSMP benötigt."),
                    true
            );
        } else {
            getLogger().warning("resource-pack-url ist leer. Das Pflicht-Resourcepack kann nicht gesendet werden.");
        }
    }

    private String message(String key) {
        return getConfig().getString("messages." + key, "&c" + key);
    }

    private Component color(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(
                getConfig().getString("messages.prefix", "&8[&cWrathSMP&8] ") + text);
    }

    private boolean hasPermission(CommandSender sender) {
        if (sender.hasPermission("wrathsmp.herzen.admin")) return true;
        sender.sendMessage(color(message("no-permission")));
        return false;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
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
        if (args.length != 3) {
            sender.sendMessage(color("&cVerwendung: /heart <set|give|remove> <spieler> <anzahl>"));
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (!target.hasPlayedBefore() && !target.isOnline()) {
            sender.sendMessage(color(message("player-not-found")));
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
            if (amount < 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            sender.sendMessage(color("&cDie Anzahl muss 0 oder größer sein."));
            return;
        }
        UUID id = target.getUniqueId();
        int current = redHearts.getOrDefault(id, getConfig().getInt("starting-red-hearts", 2));
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> redHearts.put(id, Math.min(2, amount));
            case "give" -> redHearts.put(id, Math.min(2, current + amount));
            case "remove" -> redHearts.put(id, Math.max(0, current - amount));
            default -> {
                sender.sendMessage(color("&cVerwendung: /heart <set|give|remove> <spieler> <anzahl>"));
                return;
            }
        }
        String name = target.getName() == null ? args[1] : target.getName();
        lastNames.put(id, name);
        if (redHearts.get(id) == 0) permanentlyBan(name);
        if (target.isOnline()) updateDisplay(target.getPlayer());
        saveData();
        sender.sendMessage(color(message("hearts-changed").replace("%player%", name)
                .replace("%amount%", String.valueOf(redHearts.get(id)))));
    }

    private void handlePurple(CommandSender sender, String[] args) {
        if (args.length != 2 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage(color("&cVerwendung: /purpleheart give <spieler>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(color(message("player-not-found")));
            return;
        }
        grantPurple(target);
    }

    private void resetPlayer(OfflinePlayer player) {
        UUID id = player.getUniqueId();
        redHearts.put(id, getConfig().getInt("starting-red-hearts", 2));
        playerKills.putIfAbsent(id, 0);
        purpleOwners.remove(id);
        if (player.getName() != null) lastNames.put(id, player.getName());
        if (player.isOnline()) updateDisplay(player.getPlayer());
    }

    private void handleUnban(CommandSender sender, String[] args) {
        if (args.length != 1) {
            sender.sendMessage(color("&cVerwendung: /unban <spieler|all>"));
            return;
        }
        if (args[0].equalsIgnoreCase("all")) {
            for (var entry : new ArrayList<>(Bukkit.getBanList(BanList.Type.NAME).getBanEntries())) {
                Bukkit.getBanList(BanList.Type.NAME).pardon(entry.getTarget());
            }
            Set<UUID> known = new HashSet<>();
            known.addAll(redHearts.keySet());
            known.addAll(playerKills.keySet());
            known.addAll(purpleOwners);
            for (UUID id : known) resetPlayer(Bukkit.getOfflinePlayer(id));
            for (Player online : Bukkit.getOnlinePlayers()) resetPlayer(online);
            sender.sendMessage(color(message("all-unbanned")));
        } else {
            Bukkit.getBanList(BanList.Type.NAME).pardon(args[0]);
            resetPlayer(Bukkit.getOfflinePlayer(args[0]));
            sender.sendMessage(color(message("unbanned").replace("%player%", args[0])));
        }
        saveData();
    }
}