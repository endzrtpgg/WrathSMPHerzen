package de.wrathsmp.herzen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.BanList;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.block.Block;
import org.bukkit.command.TabCompleter;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.entity.Display;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class WrathSMPHerzen extends JavaPlugin implements Listener, TabCompleter {
    private static final String RED_GLYPH = "\uE000";
    private static final String GRAY_GLYPH = "\uE002";
    private final Map<UUID, Integer> hearts = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, String> lastNames = new HashMap<>();
    private final Map<UUID, Sin> sinHearts = new HashMap<>();
    private final Map<UUID, Sin> symbols = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> lastAbilityInput = new HashMap<>();
    private final Map<UUID, BukkitTask> domeMiningTasks = new HashMap<>();
    private final Map<UUID, Integer> domeMiningTicks = new HashMap<>();
    private final Set<UUID> hiddenPlayers = new HashSet<>();
    private final Map<UUID, Component> botBaseNames = new HashMap<>();
    private final Map<UUID, Component> botRenderedNames = new HashMap<>();
    private File dataFile;
    private YamlConfiguration data;
    private NamespacedKey bundleKey, domeItemKey, domeAnchorKey, domeDisplayKey, domeOwnerKey;

    private enum Sin {
        WRATH("Wrath", "Zorn", "Lila", NamedTextColor.LIGHT_PURPLE, Material.PURPLE_BUNDLE, Sound.ITEM_FIRECHARGE_USE, Particle.FLAME),
        GLUTTONY("Gluttony", "Völlerei", "Orange", NamedTextColor.GOLD, Material.ORANGE_BUNDLE, Sound.ENTITY_PLAYER_BURP, Particle.FLAME),
        GREED("Greed", "Gier", "Gold", NamedTextColor.YELLOW, Material.YELLOW_BUNDLE, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, Particle.DUST),
        ENVY("Envy", "Neid", "Giftgrün", NamedTextColor.GREEN, Material.LIME_BUNDLE, Sound.ENTITY_ENDERMAN_TELEPORT, Particle.SPORE_BLOSSOM_AIR),
        PRIDE("Pride", "Hochmut", "Weiß/Silber", NamedTextColor.WHITE, Material.WHITE_BUNDLE, Sound.BLOCK_BEACON_ACTIVATE, Particle.END_ROD),
        LUST("Lust", "Wollust", "Knallpink", NamedTextColor.LIGHT_PURPLE, Material.PINK_BUNDLE, Sound.BLOCK_AMETHYST_BLOCK_CHIME, Particle.HEART),
        SLOTH("Sloth", "Trägheit", "Schwarz", NamedTextColor.DARK_GRAY, Material.BLACK_BUNDLE, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, Particle.SMOKE);

        final String english, german, color;
        final NamedTextColor chatColor;
        final Material item;
        final Sound sound;
        final Particle particle;
        Sin(String english, String german, String color, NamedTextColor chatColor, Material item, Sound sound, Particle particle) {
            this.english=english; this.german=german; this.color=color; this.chatColor=chatColor;
            this.item=item; this.sound=sound; this.particle=particle;
        }
        static Sin parse(String value) {
            String v=value.toLowerCase(Locale.ROOT);
            for (Sin s: values()) if (s.name().equalsIgnoreCase(v) || s.english.equalsIgnoreCase(v) || s.german.equalsIgnoreCase(v)) return s;
            return null;
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        bundleKey = new NamespacedKey(this, "sin_bundle");
        domeItemKey = new NamespacedKey(this, "glass_dome_item");
        domeAnchorKey = new NamespacedKey(this, "glass_dome_anchor");
        domeDisplayKey = new NamespacedKey(this, "glass_dome_display");
        domeOwnerKey = new NamespacedKey(this, "glass_dome_owner");
        Objects.requireNonNull(getCommand("glaskuppel")).setTabCompleter(this);
        loadData();
        getServer().getPluginManager().registerEvents(this, this);
        startBotArmyNameUpdater();
        for (Player p : Bukkit.getOnlinePlayers()) {
            initialize(p); updateDisplay(p); schedulePack(p);
        }
        getLogger().info("WrathSMPHerzen mit sieben Sünden wurde aktiviert.");
    }

    @Override public void onDisable() {
        saveData();
    }

    private void loadData() {
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        dataFile = new File(getDataFolder(), "players.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        var section=data.getConfigurationSection("players");
        if (section==null) return;
        for (String key:section.getKeys(false)) try {
            UUID id=UUID.fromString(key);
            hearts.put(id,data.getInt("players."+key+".hearts",2));
            kills.put(id,data.getInt("players."+key+".kills",0));
            lastNames.put(id,data.getString("players."+key+".name",""));
            Sin heart=Sin.parse(data.getString("players."+key+".sin-heart",""));
            Sin symbol=Sin.parse(data.getString("players."+key+".symbol",""));
            if (heart!=null) sinHearts.put(id,heart);
            if (symbol!=null) symbols.put(id,symbol);
        } catch (IllegalArgumentException ex) { getLogger().warning("Ungültige UUID: "+key); }
    }

    private void saveData() {
        if (data==null) return;
        data.set("players",null);
        Set<UUID> ids=new HashSet<>();
        ids.addAll(hearts.keySet()); ids.addAll(kills.keySet()); ids.addAll(sinHearts.keySet()); ids.addAll(symbols.keySet());
        for (UUID id:ids) {
            String path="players."+id;
            data.set(path+".hearts",hearts.getOrDefault(id,2));
            data.set(path+".kills",kills.getOrDefault(id,0));
            data.set(path+".name",lastNames.getOrDefault(id,""));
            data.set(path+".sin-heart",sinHearts.containsKey(id)?sinHearts.get(id).name():null);
            data.set(path+".symbol",symbols.containsKey(id)?symbols.get(id).name():null);
        }
        try { data.save(dataFile); } catch(IOException ex) { getLogger().severe("Speichern fehlgeschlagen: "+ex.getMessage()); }
    }

    private void initialize(Player p) {
        UUID id=p.getUniqueId();
        hearts.putIfAbsent(id,getConfig().getInt("starting-hearts",2));
        kills.putIfAbsent(id,0);
        lastNames.put(id,p.getName());
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player joining = e.getPlayer();
        initialize(joining);
        updateDisplay(joining);
        schedulePack(joining);
        saveData();
    }

    @EventHandler public void onRespawn(PlayerRespawnEvent e) {
        Bukkit.getScheduler().runTask(this,()->updateDisplay(e.getPlayer()));
    }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        Player victim=e.getEntity(), killer=victim.getKiller();
        int remaining=Math.max(0,hearts.getOrDefault(victim.getUniqueId(),2)-1);
        hearts.put(victim.getUniqueId(),remaining);
        victim.sendMessage(msg("&cDu hast ein Herz verloren. Verbleibend: &e"+remaining));
        if (remaining==0) permanentlyBan(victim.getName());
        if (killer!=null && !killer.equals(victim)) {
            initialize(killer);
            kills.merge(killer.getUniqueId(),1,Integer::sum);
            // Greed's curse: whoever kills a player carrying the Greed heart loses one normal heart.
            if (sinHearts.get(victim.getUniqueId())==Sin.GREED) {
                int n=Math.max(0,hearts.getOrDefault(killer.getUniqueId(),2)-1);
                hearts.put(killer.getUniqueId(),n);
                killer.sendMessage(msg("&6Der Fluch der Gier trifft dich: Du hast ein Herz verloren. Verbleibend: "+n));
                if(n==0) permanentlyBan(killer.getName());
                pulse(killer,Sin.GREED);
            }
            updateDisplay(killer);
        }
        updateDisplay(victim); saveData();
    }

    private void permanentlyBan(String name) {
        Bukkit.getBanList(BanList.Type.NAME).addBan(name,"Du hast alle Herzen verloren.",null,"WrathSMPHerzen");
        Player p=Bukkit.getPlayerExact(name);
        if(p!=null) p.kick(Component.text("Du hast alle Herzen verloren. Permanent gebannt.",NamedTextColor.RED));
    }

    private void startBotArmyNameUpdater() {
        // BotArmy 1.13.x uses named Mannequin entities. Keep the integration optional.
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (Bukkit.getPluginManager().getPlugin("BotArmy") == null) return;
            Set<UUID> seen = new HashSet<>();
            for (World world : Bukkit.getWorlds()) {
                for (Entity entity : world.getEntities()) {
                    if (entity.getType() != EntityType.MANNEQUIN || entity.customName() == null) continue;
                    UUID id = entity.getUniqueId();
                    seen.add(id);
                    Component current = entity.customName();
                    Component rendered = botRenderedNames.get(id);
                    if (rendered == null || !rendered.equals(current)) {
                        // BotArmy changed the bot name: remember its new unmodified name.
                        botBaseNames.put(id, current);
                    }
                    Component base = botBaseNames.getOrDefault(id, current);
                    Component withHearts = Component.text(RED_GLYPH + " ")
                            .append(base)
                            .append(Component.text(" " + RED_GLYPH));
                    if (!withHearts.equals(current)) {
                        entity.customName(withHearts);
                        entity.setCustomNameVisible(true);
                    }
                    botRenderedNames.put(id, withHearts);
                }
            }
            botBaseNames.keySet().removeIf(id -> !seen.contains(id));
            botRenderedNames.keySet().removeIf(id -> !seen.contains(id));
        }, 20L, 20L);
    }

    private void updateDisplay(Player p) {
        Scoreboard board=Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName="wsh_"+p.getUniqueId().toString().replace("-","").substring(0,12);
        Team team=board.getTeam(teamName);
        if(team==null) team=board.registerNewTeam(teamName);
        if(!team.hasEntry(p.getName())) team.addEntry(p.getName());
        int n=Math.max(0,hearts.getOrDefault(p.getUniqueId(),2));
        Sin sin=sinHearts.get(p.getUniqueId());
        String filled=sin==null?RED_GLYPH:sinGlyph(sin);
        team.prefix(Component.text((n>=1?filled:GRAY_GLYPH)+" "));
        team.suffix(Component.text(" "+(n>=2?filled:GRAY_GLYPH)));
        team.setOption(Team.Option.NAME_TAG_VISIBILITY,Team.OptionStatus.ALWAYS);
        team.setCanSeeFriendlyInvisibles(false);
    }

    private String sinGlyph(Sin sin) {
        return switch(sin) {
            case WRATH -> "\uE010";
            case GLUTTONY -> "\uE011";
            case GREED -> "\uE012";
            case ENVY -> "\uE013";
            case PRIDE -> "\uE014";
            case LUST -> "\uE015";
            case SLOTH -> "\uE016";
        };
    }

    private static final String RESOURCE_PACK_URL =
            "https://raw.githubusercontent.com/endzrtpgg/WrathSMPHerzen/main/WrathSMPHerzen-ResourcePack.zip?v=heart-fix-5";

    private void schedulePack(Player player) {
        // Wait until the proxy/server switch has settled before showing the resource-pack prompt.
        if (!getConfig().getBoolean("resource-pack.enabled", true)) return;
        UUID playerId = player.getUniqueId();
        long delay = Math.max(0L, getConfig().getLong("resource-pack.delay-ticks", 40L));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            Player online = Bukkit.getPlayer(playerId);
            if (online != null && online.isOnline()) sendPack(online);
        }, delay);
    }

    private void sendPack(Player p) {
        if (!getConfig().getBoolean("resource-pack.enabled", true)) return;
        p.setResourcePack(RESOURCE_PACK_URL, (byte[]) null,
                Component.text("WrathSMP Herzen – Custom Hearts"), true);
    }

    private Component msg(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(getConfig().getString("messages.prefix","&8[&5WrathSMP&8] ")+s);
    }

    private boolean admin(CommandSender sender) {
        if(sender.hasPermission("wrathsmp.herzen.admin")) return true;
        sender.sendMessage(msg("&cDafür hast du keine Rechte.")); return false;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] a) {
        if(!admin(sender)) return true;
        switch(command.getName().toLowerCase(Locale.ROOT)) {
            case "heart" -> heartCommand(sender,a);
            case "sinheart" -> sinHeartCommand(sender,a);
            case "sinbundle" -> bundleCommand(sender,a);
            case "symbol" -> symbolCommand(sender,a);
            case "unban" -> unbanCommand(sender,a);
            case "glaskuppel" -> glassDomeCommand(sender,a);
            default -> { return false; }
        }
        return true;
    }

    private void heartCommand(CommandSender s,String[] a) {
        if(a.length!=3) { s.sendMessage(msg("&c/heart <set|give|remove> <spieler> <anzahl>")); return; }
        OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);
        if(!t.hasPlayedBefore()&&!t.isOnline()) { s.sendMessage(msg("&cSpieler nicht gefunden.")); return; }
        int amount;
        try { amount=Integer.parseInt(a[2]); if(amount<0) throw new NumberFormatException(); }
        catch(NumberFormatException ex) { s.sendMessage(msg("&cAnzahl muss >= 0 sein.")); return; }
        UUID id=t.getUniqueId(); int current=hearts.getOrDefault(id,2);
        switch(a[0].toLowerCase(Locale.ROOT)) {
            case "set" -> hearts.put(id,Math.min(2,amount));
            case "give" -> hearts.put(id,Math.min(2,current+amount));
            case "remove" -> hearts.put(id,Math.max(0,current-amount));
            default -> { s.sendMessage(msg("&c/heart <set|give|remove> <spieler> <anzahl>")); return; }
        }
        if(t.getName()!=null) lastNames.put(id,t.getName());
        if(hearts.get(id)==0) permanentlyBan(t.getName()==null?a[1]:t.getName());
        if(t.isOnline()) updateDisplay(t.getPlayer());
        saveData(); s.sendMessage(msg("&aHerzen aktualisiert: &e"+hearts.get(id)));
    }

    private void sinHeartCommand(CommandSender s,String[] a) {
        if(a.length!=3 || !(a[0].equalsIgnoreCase("give")||a[0].equalsIgnoreCase("remove")||a[0].equalsIgnoreCase("set"))) {
            s.sendMessage(msg("&c/sinheart <give|remove|set> <spieler> <wrath|gluttony|greed|envy|pride|lust|sloth>")); return;
        }
        OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]); Sin sin=Sin.parse(a[2]);
        if(sin==null || (!t.hasPlayedBefore()&&!t.isOnline())) { s.sendMessage(msg("&cSpieler oder Sünde nicht gefunden.")); return; }
        UUID id=t.getUniqueId();
        if(a[0].equalsIgnoreCase("remove")) { sinHearts.remove(id); symbols.remove(id); }
        else { sinHearts.put(id,sin); symbols.remove(id); }
        if(t.getName()!=null) lastNames.put(id,t.getName());
        if(t.isOnline()) updateDisplay(t.getPlayer());
        saveData(); s.sendMessage(msg("&aSündenherz für &e"+a[1]+"&a: "+(a[0].equalsIgnoreCase("remove")?"entfernt":sin.english)));
    }

    private void bundleCommand(CommandSender s,String[] a) {
        if(a.length!=3 || !a[0].equalsIgnoreCase("give")) {
            s.sendMessage(msg("&c/sinbundle give <spieler> <sünde>")); return;
        }
        Player target=Bukkit.getPlayerExact(a[1]);
        Sin sin=Sin.parse(a[2]);
        if(target==null || sin==null) { s.sendMessage(msg("&cSpieler muss online sein und die Sünde muss gültig sein.")); return; }
        Map<Integer,ItemStack> leftovers=target.getInventory().addItem(createBundle(sin));
        leftovers.values().forEach(item->target.getWorld().dropItemNaturally(target.getLocation(),item));
        target.sendMessage(msg("&dDu hast das "+sin.english+"-Bundle erhalten."));
        s.sendMessage(msg("&a"+sin.english+"-Bundle an "+target.getName()+" gegeben."));
        pulse(target,sin);
    }

    private void symbolCommand(CommandSender s,String[] a) {
        if(a.length!=2||!a[0].equalsIgnoreCase("reset")) { s.sendMessage(msg("&c/symbol reset <spieler>")); return; }
        OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]); symbols.remove(t.getUniqueId()); saveData();
        s.sendMessage(msg("&aSymbolstatus zurückgesetzt."));
    }

    private void unbanCommand(CommandSender s,String[] a) {
        if(a.length!=1) { s.sendMessage(msg("&c/unban <spieler|all>")); return; }
        if(a[0].equalsIgnoreCase("all")) {
            for(var entry:new ArrayList<>(Bukkit.getBanList(BanList.Type.NAME).getBanEntries())) Bukkit.getBanList(BanList.Type.NAME).pardon(entry.getTarget());
            Set<UUID> ids=new HashSet<>(hearts.keySet());
            for(UUID id:ids) {
                hearts.put(id,getConfig().getInt("starting-hearts",2));
                sinHearts.remove(id);
                symbols.remove(id);
            }
            for(Player p:Bukkit.getOnlinePlayers()) updateDisplay(p);
            s.sendMessage(msg("&aAlle Spieler entbannt und Herzen zurückgesetzt."));
        } else {
            Bukkit.getBanList(BanList.Type.NAME).pardon(a[0]);
            OfflinePlayer t=Bukkit.getOfflinePlayer(a[0]); hearts.put(t.getUniqueId(),getConfig().getInt("starting-hearts",2));
            sinHearts.remove(t.getUniqueId()); symbols.remove(t.getUniqueId());
            if(t.isOnline()) updateDisplay(t.getPlayer());
            s.sendMessage(msg("&aSpieler entbannt und zurückgesetzt."));
        }
        saveData();
    }

    private ItemStack createBundle(Sin sin) {
        ItemStack item=new ItemStack(sin.item); ItemMeta meta=item.getItemMeta();
        meta.displayName(Component.text(sin.english+" Bundle",sin.chatColor));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Rechtsklick = " + abilityName(sin, 1), NamedTextColor.WHITE));
        lore.add(Component.text("- " + abilityDescription(sin, 1), NamedTextColor.GRAY));
        lore.add(Component.text("Linksklick = " + abilityName(sin, 2), NamedTextColor.WHITE));
        lore.add(Component.text("- " + abilityDescription(sin, 2), NamedTextColor.GRAY));
        lore.add(Component.text("Shift + Rechtsklick = " + abilityName(sin, 3), NamedTextColor.WHITE));
        lore.add(Component.text("- " + abilityDescription(sin, 3), NamedTextColor.GRAY));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(bundleKey,PersistentDataType.STRING,sin.name());
        item.setItemMeta(meta); return item;
    }

    private void tryAscend(Player p,ItemStack item) {
        if(item==null||!item.hasItemMeta()) return;
        String raw=item.getItemMeta().getPersistentDataContainer().get(bundleKey,PersistentDataType.STRING);
        Sin bundle=raw==null?null:Sin.parse(raw);
        if(bundle==null) return;
        Sin heart=sinHearts.get(p.getUniqueId());
        if(heart!=bundle) {
            p.sendMessage(msg("&cDu brauchst das passende "+bundle.english+"-Herz, um dieses Bundle zu benutzen."));
            return;
        }
        if(symbols.containsKey(p.getUniqueId())) {
            p.sendMessage(msg("&cDu bist bereits ein Symbol."));
            return;
        }
        symbols.put(p.getUniqueId(),bundle);
        p.sendMessage(msg("&dDu bist zum Symbol von "+bundle.english+" aufgestiegen! Halte dein Bundle in der Haupthand für Fähigkeiten."));
        playAscension(p, bundle); saveData();
    }


    private ItemStack createGlassDomeItem() {
        ItemStack item = new ItemStack(Material.GLASS);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("DisplayCase", NamedTextColor.AQUA));
        meta.lore(List.of(Component.text("Platziere eine DisplayCase.", NamedTextColor.GRAY),
                Component.text("Rechtsklick: Special-Bundle einsetzen/entnehmen.", NamedTextColor.GRAY),
                Component.text("Schleichen + Rechtsklick: leere Case aufnehmen.", NamedTextColor.GRAY)));
        meta.getPersistentDataContainer().set(domeItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private void glassDomeCommand(CommandSender sender, String[] args) {
        if ((args.length < 1 || args.length > 2) || !(args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("remove"))) {
            sender.sendMessage(msg("&c/glasskuppel <give|remove> [spieler|@a]")); return;
        }
        boolean remove = args[0].equalsIgnoreCase("remove");
        if (args.length == 1 || args[1].equalsIgnoreCase("@a")) {
            if (!remove) {
                for (Player target : Bukkit.getOnlinePlayers()) giveDome(target);
                sender.sendMessage(msg("&aJeder Online-Spieler hat eine DisplayCase erhalten."));
            } else {
                int count = 0;
                for (World world : Bukkit.getWorlds()) for (Entity entity : new ArrayList<>(world.getEntities())) {
                    if (entity instanceof ArmorStand stand && isDomeAnchor(stand)) {
                        UUID owner = domeOwner(stand);
                        removeDome(stand, owner != null);
                        count++;
                    }
                }
                sender.sendMessage(msg("&a" + count + " DisplayCases entfernt; Besitzer erhalten ihre leere Case zurück, sofern online."));
            }
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { sender.sendMessage(msg("&cSpieler muss online sein.")); return; }
        if (!remove) {
            giveDome(target);
            sender.sendMessage(msg("&aDisplayCase an &e" + target.getName() + " &agegeben."));
        } else {
            int count = 0;
            for (World world : Bukkit.getWorlds()) for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (entity instanceof ArmorStand stand && isDomeAnchor(stand)
                        && target.getUniqueId().equals(domeOwner(stand))) {
                    removeDome(stand, true); count++;
                }
            }
            sender.sendMessage(msg("&a" + count + " DisplayCases von " + target.getName() + " entfernt und zurückgegeben."));
        }
    }

    private void giveDome(Player target) {
        Map<Integer, ItemStack> leftovers = target.getInventory().addItem(createGlassDomeItem());
        leftovers.values().forEach(item -> target.getWorld().dropItemNaturally(target.getLocation(), item));
    }

    private boolean isDomeItem(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(domeItemKey, PersistentDataType.BYTE);
    }

    private boolean isDomeAnchor(ArmorStand stand) {
        return stand.getPersistentDataContainer().has(domeAnchorKey, PersistentDataType.BYTE);
    }

    private UUID domeOwner(ArmorStand stand) {
        String raw = stand.getPersistentDataContainer().get(domeOwnerKey, PersistentDataType.STRING);
        try { return raw == null ? null : UUID.fromString(raw); } catch (IllegalArgumentException ex) { return null; }
    }

    private ItemDisplay domeItemDisplay(ArmorStand anchor) {
        return anchor.getWorld().getNearbyEntities(anchor.getLocation(), 1.5, 1.5, 1.5).stream()
                .filter(entity -> entity instanceof ItemDisplay)
                .map(entity -> (ItemDisplay) entity)
                .filter(entity -> entity.getPersistentDataContainer().has(domeDisplayKey, PersistentDataType.BYTE))
                .findFirst().orElse(null);
    }

    private void spawnCasePart(World world, Location at, Material material, float sx, float sy, float sz) {
        world.spawn(at, BlockDisplay.class, display -> {
            display.setBlock(material.createBlockData());
            display.setPersistent(true);
            display.setTransformation(new org.bukkit.util.Transformation(
                    new Vector3f(-sx / 2f, -sy / 2f, -sz / 2f),
                    new AxisAngle4f(0, 0, 1, 0), new Vector3f(sx, sy, sz),
                    new AxisAngle4f(0, 0, 1, 0)));
            display.getPersistentDataContainer().set(domeDisplayKey, PersistentDataType.BYTE, (byte) 1);
        });
    }

    private void placeGlassDome(Player player, Block clicked, BlockFace face) {
        Block target = clicked.getRelative(face);
        Location base = new Location(player.getWorld(), target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        if (!target.getType().isAir() || !target.getRelative(BlockFace.UP).getType().isAir()) {
            player.sendMessage(msg("&cHier ist kein Platz für die DisplayCase.")); return;
        }
        World world = player.getWorld();
        spawnCasePart(world, base.clone().add(0, 0.105, 0), Material.POLISHED_BLACKSTONE, 1.08f, 0.21f, 1.08f);
        spawnCasePart(world, base.clone().add(0, 0.235, 0), Material.POLISHED_BLACKSTONE_SLAB, 1.02f, 0.07f, 1.02f);
        spawnCasePart(world, base.clone().add(0, 0.275, 0), Material.POLISHED_DEEPSLATE, 0.94f, 0.025f, 0.94f);
        Material glass = Material.GLASS;
        float frame = 0.012f;
        double low = 0.31, high = 1.16;
        for (double x : new double[]{-0.48, 0.48}) for (double z : new double[]{-0.48, 0.48})
            spawnCasePart(world, base.clone().add(x, (low + high) / 2, z), glass, frame, (float)(high-low), frame);
        for (double y : new double[]{low, high}) {
            spawnCasePart(world, base.clone().add(0, y, -0.48), glass, 0.96f, frame, frame);
            spawnCasePart(world, base.clone().add(0, y, 0.48), glass, 0.96f, frame, frame);
            spawnCasePart(world, base.clone().add(-0.48, y, 0), glass, frame, frame, 0.96f);
            spawnCasePart(world, base.clone().add(0.48, y, 0), glass, frame, frame, 0.96f);
        }
        float panel = 0.004f;
        float wallHeight = (float)(high - low - 0.025);
        double wallY = (low + high) / 2;
        spawnCasePart(world, base.clone().add(0, wallY, -0.475), glass, 0.94f, wallHeight, panel);
        spawnCasePart(world, base.clone().add(0, wallY, 0.475), glass, 0.94f, wallHeight, panel);
        spawnCasePart(world, base.clone().add(-0.475, wallY, 0), glass, panel, wallHeight, 0.94f);
        spawnCasePart(world, base.clone().add(0.475, wallY, 0), glass, panel, wallHeight, 0.94f);
        spawnCasePart(world, base.clone().add(0, high, 0), glass, 0.96f, panel, 0.96f);
        spawnCasePart(world, base.clone().add(0, 1.205, 0), Material.POLISHED_BLACKSTONE, 0.34f, 0.07f, 0.34f);
        spawnCasePart(world, base.clone().add(0, 1.255, 0), Material.POLISHED_BLACKSTONE_SLAB, 0.25f, 0.045f, 0.25f);
        spawnCasePart(world, base.clone().add(0, 1.292, 0), Material.POLISHED_BLACKSTONE_BUTTON, 0.18f, 0.035f, 0.18f);
        for (double x : new double[]{-0.16, -0.055, 0.055, 0.16})
            spawnCasePart(world, base.clone().add(x, 1.205, 0.37), Material.LIGHT_GRAY_STAINED_GLASS, 0.055f, 0.012f, 0.055f);
        ArmorStand anchor = world.spawn(base.clone().add(0, 0.28, 0), ArmorStand.class, stand -> {
            stand.setInvisible(true); stand.setMarker(false); stand.setSmall(true); stand.setCollidable(false);
            stand.setGravity(false); stand.setInvulnerable(true); stand.setPersistent(true);
            stand.getPersistentDataContainer().set(domeAnchorKey, PersistentDataType.BYTE, (byte) 1);
            stand.getPersistentDataContainer().set(domeOwnerKey, PersistentDataType.STRING, player.getUniqueId().toString());
        });
        world.spawn(base.clone().add(0, 0.735, 0), ItemDisplay.class, display -> {
            display.setItemStack(new ItemStack(Material.AIR));
            display.setBillboard(Display.Billboard.FIXED);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            display.setTransformation(new org.bukkit.util.Transformation(new Vector3f(0, 0, 0),
                    new AxisAngle4f(0, 0, 1, 0), new Vector3f(0.72f, 0.72f, 0.72f),
                    new AxisAngle4f(0, 1, 0, 0)));
            display.setPersistent(true);
            // Register the floating item display so insert/take logic can find it.
            display.getPersistentDataContainer().set(domeDisplayKey, PersistentDataType.BYTE, (byte) 1);
        });
        // Invisible barrier blocks provide real player collision; display entities alone are non-solid.
        target.setType(Material.BARRIER, false);
        target.getRelative(BlockFace.UP).setType(Material.BARRIER, false);
        player.getInventory().getItemInMainHand().subtract(1);
    }

    private void insertBundle(Player player, ArmorStand anchor, ItemStack bundle) {
        String raw = bundle.getItemMeta().getPersistentDataContainer().get(bundleKey, PersistentDataType.STRING);
        Sin sin = raw == null ? null : Sin.parse(raw);
        if (sin == null) return;
        ItemDisplay display = domeItemDisplay(anchor);
        if (display == null) return;
        if (display.getItemStack() != null && display.getItemStack().getType() != Material.AIR) {
            player.sendMessage(msg("&cIn dieser DisplayCase ist bereits ein Bundle.")); return;
        }
        display.setItemStack(bundle.clone());
        display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        bundle.subtract(1);
        player.playSound(anchor.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.25f);
        player.sendMessage(msg("&d" + sin.english + "-Bundle wird jetzt ausgestellt."));
        final Location center = display.getLocation().clone();
        final float[] yaw = {0.0f};
        final long started = System.currentTimeMillis();
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            if (!display.isValid() || !anchor.isValid()
                    || display.getItemStack() == null || display.getItemStack().getType() == Material.AIR) {
                task.cancel(); return;
            }
            yaw[0] = (yaw[0] + 1.5f) % 360.0f;
            double bob = Math.sin((System.currentTimeMillis() - started) / 650.0) * 0.018;
            display.teleport(center.clone().add(0, bob, 0));
            display.setRotation(yaw[0], 0.0f);
        }, 1L, 1L);
    }

    private void takeBundle(Player player, ArmorStand anchor) {
        ItemDisplay display = domeItemDisplay(anchor);
        if (display == null || display.getItemStack() == null || display.getItemStack().getType() == Material.AIR) {
            player.sendMessage(msg("&7Die DisplayCase ist leer.")); return;
        }
        ItemStack item = display.getItemStack().clone();
        display.setItemStack(new ItemStack(Material.AIR));
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        leftovers.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        player.playSound(anchor.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.8f);
        player.sendMessage(msg("&aBundle aus der DisplayCase genommen."));
    }

    private void removeDome(ArmorStand anchor, boolean returnToOwner) {
        UUID owner = domeOwner(anchor);
        ItemDisplay item = domeItemDisplay(anchor);
        if (item != null) item.remove();
        Location center = anchor.getLocation().clone();
        World world = anchor.getWorld();
        for (Entity entity : new ArrayList<>(world.getNearbyEntities(center, 1.5, 2.0, 1.5))) {
            if (entity instanceof BlockDisplay part
                    && part.getPersistentDataContainer().has(domeDisplayKey, PersistentDataType.BYTE)) part.remove();
        }
        // Remove the invisible collision column along with the display entities.
        Block collisionBase = world.getBlockAt(center.getBlockX(), center.getBlockY(), center.getBlockZ());
        if (collisionBase.getType() == Material.BARRIER) collisionBase.setType(Material.AIR);
        Block collisionTop = collisionBase.getRelative(BlockFace.UP);
        if (collisionTop.getType() == Material.BARRIER) collisionTop.setType(Material.AIR);
        // Flush client block updates so removed invisible collision blocks cannot remain as ghost blocks.
        world.getPlayers().forEach(viewer -> {
            viewer.sendBlockChange(collisionBase.getLocation(), collisionBase.getBlockData());
            viewer.sendBlockChange(collisionTop.getLocation(), collisionTop.getBlockData());
        });
        anchor.remove();
        if (returnToOwner && owner != null) {
            Player player = Bukkit.getPlayer(owner);
            if (player != null) {
                if (item != null && item.getItemStack() != null && item.getItemStack().getType() != Material.AIR) {
                    Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item.getItemStack().clone());
                    leftovers.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                }
                giveDome(player);
            }
        }
    }

    @EventHandler public void onDisplayCaseMine(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        var hit = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(),
                5.0, 0.45, entity -> entity instanceof BlockDisplay
                        && entity.getPersistentDataContainer().has(domeDisplayKey, PersistentDataType.BYTE));
        if (hit == null || hit.getHitEntity() == null) return;
        event.setCancelled(true);
        // Only diamond/netherite pickaxes may start the long mining action.
        // Without this guard, punching the display accidentally started a 9.5s
        // timer that removed the case even when the tool was not valid.
        Material heldType = player.getInventory().getItemInMainHand().getType();
        if (heldType != Material.DIAMOND_PICKAXE && heldType != Material.NETHERITE_PICKAXE) return;
        UUID id = player.getUniqueId();
        if (domeMiningTasks.containsKey(id)) return;
        Location hitAt = hit.getHitEntity().getLocation();
        ArmorStand anchor = hitAt.getWorld().getNearbyEntities(hitAt, 1.8, 1.8, 1.8).stream()
                .filter(entity -> entity instanceof ArmorStand).map(entity -> (ArmorStand) entity)
                .filter(this::isDomeAnchor).findFirst().orElse(null);
        if (anchor == null) return;
        UUID anchorId = anchor.getUniqueId();
        domeMiningTicks.put(id, 0);
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!player.isOnline() || !anchor.isValid() || !anchor.getUniqueId().equals(anchorId)) {
                BukkitTask running = domeMiningTasks.remove(id); domeMiningTicks.remove(id);
                if (running != null) running.cancel(); return;
            }
            var currentHit = player.getWorld().rayTraceEntities(player.getEyeLocation(), player.getEyeLocation().getDirection(),
                    5.0, 0.45, entity -> entity instanceof BlockDisplay
                            && entity.getPersistentDataContainer().has(domeDisplayKey, PersistentDataType.BYTE));
            if (currentHit == null || currentHit.getHitEntity() == null
                    || !currentHit.getHitEntity().getWorld().equals(anchor.getWorld())
                    || currentHit.getHitEntity().getLocation().distanceSquared(anchor.getLocation()) > 4.0) {
                BukkitTask running = domeMiningTasks.remove(id); domeMiningTicks.remove(id);
                if (running != null) running.cancel();
                return;
            }
            int ticks = domeMiningTicks.merge(id, 1, Integer::sum);
            // Visible mining feedback without the vanilla crack/progress overlay.
            if (ticks % 5 == 0) {
                Location fx = anchor.getLocation().clone().add(0, 0.48, 0);
                World w = anchor.getWorld();
                w.spawnParticle(Particle.BLOCK, fx, 5, 0.38, 0.42, 0.38, 0.02,
                        Material.GLASS.createBlockData());
                w.spawnParticle(Particle.BLOCK, fx.clone().add(0, -0.18, 0), 3, 0.32, 0.08, 0.32, 0.01,
                        Material.POLISHED_BLACKSTONE.createBlockData());
                w.spawnParticle(Particle.CRIT, fx, 2, 0.28, 0.3, 0.28, 0.03);
                if (ticks % 20 == 0) player.playSound(fx, Sound.BLOCK_GLASS_HIT, 0.35f, 0.8f + (ticks % 60) / 100f);
            }
            if (ticks < 190) return;
            Location breakFx = anchor.getLocation().clone().add(0, 0.55, 0);
            anchor.getWorld().spawnParticle(Particle.BLOCK, breakFx, 55, 0.55, 0.55, 0.55, 0.08,
                    Material.GLASS.createBlockData());
            anchor.getWorld().spawnParticle(Particle.BLOCK, breakFx.clone().add(0, -0.25, 0), 24, 0.48, 0.12, 0.48, 0.06,
                    Material.POLISHED_BLACKSTONE.createBlockData());
            anchor.getWorld().playSound(breakFx, Sound.BLOCK_GLASS_BREAK, 0.8f, 0.9f);
            BukkitTask running = domeMiningTasks.remove(id); domeMiningTicks.remove(id);
            if (running != null) running.cancel();
            ItemStack tool = player.getInventory().getItemInMainHand();
            boolean properPickaxe = tool.getType() == Material.DIAMOND_PICKAXE || tool.getType() == Material.NETHERITE_PICKAXE;
            ItemDisplay displayed = domeItemDisplay(anchor);
            ItemStack bundle = displayed == null || displayed.getItemStack() == null || displayed.getItemStack().getType() == Material.AIR
                    ? null : displayed.getItemStack().clone();
            removeDome(anchor, false);
            if (properPickaxe) {
                giveDome(player);
                if (bundle != null) {
                    Map<Integer, ItemStack> leftovers = player.getInventory().addItem(bundle);
                    leftovers.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                }
            }
        }, 1L, 1L);
        domeMiningTasks.put(id, task);
    }

    @EventHandler public void onDomeEntityInteract(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof ArmorStand anchor) || !isDomeAnchor(anchor)) return;
        e.setCancelled(true);
        Player player = e.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (player.isSneaking()) {
            ItemDisplay display = domeItemDisplay(anchor);
            if (display != null && display.getItemStack() != null && display.getItemStack().getType() != Material.AIR) {
                takeBundle(player, anchor); return;
            }
            removeDome(anchor, false);
            giveDome(player);
            player.sendMessage(msg("&aLeere DisplayCase aufgenommen."));
            return;
        }
        if (held.hasItemMeta() && held.getItemMeta().getPersistentDataContainer().has(bundleKey, PersistentDataType.STRING))
            insertBundle(player, anchor, held);
        else takeBundle(player, anchor);
    }

    @EventHandler public void onInteract(PlayerInteractEvent e) {
        if(e.getHand()!=EquipmentSlot.HAND) return;
        Player p=e.getPlayer();
        if (e.getAction()==Action.RIGHT_CLICK_BLOCK && e.getClickedBlock()!=null) {
            Block clicked = e.getClickedBlock();
            ItemStack heldNow=p.getInventory().getItemInMainHand();
            // The dome's invisible collision barriers receive block clicks before its
            // tiny/invisible anchor entity can be targeted. Route those clicks to the case.
            if (clicked.getType() == Material.BARRIER) {
                ArmorStand anchor = clicked.getWorld().getNearbyEntities(
                        clicked.getLocation().add(0.5, 0.5, 0.5), 2.0, 2.0, 2.0).stream()
                        .filter(entity -> entity instanceof ArmorStand)
                        .map(entity -> (ArmorStand) entity)
                        .filter(this::isDomeAnchor)
                        .min(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(
                                clicked.getLocation().add(0.5, 0.5, 0.5))))
                        .orElse(null);
                if (anchor != null) {
                    e.setCancelled(true);
                    if (heldNow.hasItemMeta()
                            && heldNow.getItemMeta().getPersistentDataContainer().has(bundleKey, PersistentDataType.STRING)) {
                        insertBundle(p, anchor, heldNow);
                    } else {
                        takeBundle(p, anchor);
                    }
                    return;
                }
            }
            if (isDomeItem(heldNow)) {
                e.setCancelled(true); placeGlassDome(p,clicked,e.getBlockFace()); return;
            }
        }

        ItemStack held=p.getInventory().getItemInMainHand();
        Sin activeSymbol=symbols.get(p.getUniqueId());
        if(activeSymbol!=null) {
            if(!isMatchingSymbolBundle(held,activeSymbol)) return;
            // Some clients/plugins can emit a second, different click action for one physical click.
            // Ignore that duplicate so a right-click can never fall through into the left-click ability.
            long inputNow = System.currentTimeMillis();
            long previousInput = lastAbilityInput.getOrDefault(p.getUniqueId(), 0L);
            if (inputNow - previousInput < 150L) {
                e.setCancelled(true);
                return;
            }
            lastAbilityInput.put(p.getUniqueId(), inputNow);
            switch (e.getAction()) {
                case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> {
                    e.setCancelled(true);
                    useAbility(p, activeSymbol, p.isSneaking() ? 3 : 1);
                }
                case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> {
                    e.setCancelled(true);
                    useAbility(p, activeSymbol, 2);
                }
                default -> {
                    // Andere Interaktionsarten lösen keine Fähigkeit aus.
                }
            }
            return;
        }
        if(e.getAction().isRightClick() && held.hasItemMeta()
                && held.getItemMeta().getPersistentDataContainer().has(bundleKey,PersistentDataType.STRING)) {
            e.setCancelled(true);
            tryAscend(p,held);
        }
    }

    private void useAbility(Player p,Sin sin,int slot) {
        String key=p.getUniqueId()+":"+sin.name()+":"+slot;
        long now=System.currentTimeMillis(), until=cooldowns.getOrDefault(key,0L);
        if(now<until) { p.sendActionBar(Component.text("✖ "+abilityName(sin,slot)+" – Cooldown: "+((until-now+999)/1000)+"s",NamedTextColor.RED)); return; }
        int cd=getConfig().getInt("abilities.cooldown-seconds",5);
        ItemStack held = p.getInventory().getItemInMainHand();
        if (!isMatchingSymbolBundle(held, sin)) {
            p.sendActionBar(Component.text("Halte dein " + sin.english + "-Bundle in der Haupthand!", NamedTextColor.RED));
            return;
        }
        // Only start cooldown after a successful activation attempt.
        cooldowns.put(key,now+cd*1000L);
        p.sendActionBar(Component.text("✓ "+abilityName(sin,slot)+" – Cooldown: "+cd+"s",NamedTextColor.GREEN));
        pulse(p,sin);
        switch(sin) {
            case WRATH -> {
                if(slot==1) swapWithTarget(p);
                if(slot==2) wrathVeil(p);
                if(slot==3) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,1200,3));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,1200,4));
                    startFlameAura(p);
                    p.sendMessage(msg("&5Dein Zorn entfesselt sich! Stärke IV und 10 goldene Extraherzen für 60 Sekunden!"));
                }
            }
            case GLUTTONY -> {
                if(slot==1) p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,1200,1));
                if(slot==2) { p.setHealth(Math.min(p.getMaxHealth(),p.getHealth()+4)); p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,1200,1)); }
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,1200,0)); p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE,1200,1)); }
            }
            case GREED -> {
                if(slot==1) { Player t=findTarget(p,12); if(t!=null) { t.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,1200,0)); t.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,1200,0)); } else noTarget(p); }
                if(slot==2) { p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,1200,1)); p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,1200,0)); }
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,1200,1)); p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,1200,1)); }
            }
            case ENVY -> {
                if(slot==1) { Player t=findTarget(p,12); if(t==null) noTarget(p); else copyEffect(p,t); }
                if(slot==2) { p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,1200,0)); p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,1200,1)); }
                if(slot==3) { Player t=findTarget(p,16); if(t==null) noTarget(p); else { t.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,200,0)); t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,1200,1)); } }
            }
            case PRIDE -> {
                if(slot==1) p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,1200,1));
                if(slot==2) affectNearby(p,6,new PotionEffect(PotionEffectType.SLOWNESS,1200,1));
                if(slot==3) p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,1200,2));
            }
            case LUST -> {
                if(slot==1) { Player t=findTarget(p,14); if(t==null) noTarget(p); else pullTarget(p,t); }
                if(slot==2) affectNearby(p,6,new PotionEffect(PotionEffectType.SLOWNESS,1200,0));
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,1200,2)); p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,1200,0)); }
            }
            case SLOTH -> {
                if(slot==1) affectNearby(p,7,new PotionEffect(PotionEffectType.SLOWNESS,1200,2));
                if(slot==2) { p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,1200,1)); p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,1200,1)); }
                if(slot==3) { Player t=findTarget(p,14); if(t==null) noTarget(p); else { t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,1200,5)); t.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST,1200,250)); } }
            }
        }
    }

    private void wrathVeil(Player p) {
        // Vanilla invisibility hides the player model but deliberately leaves armor
        // and held items visible. Do not hide the entity or send fake equipment packets.
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,1200,0,true,false,true));
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(p) && viewer.getWorld().equals(p.getWorld())
                    && viewer.getLocation().distanceSquared(p.getLocation()) <= 100) {
                viewer.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,100,0,true,false,true));
            }
        }
        wrathDarkPulse(p.getLocation());
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline()) p.removePotionEffect(PotionEffectType.INVISIBILITY);
        }, 1200L);
        p.sendMessage(msg("&5Dein Skin ist 60 Sekunden unsichtbar – Rüstung und gehaltene Items bleiben sichtbar."));
    }

    private void startFlameAura(Player player) {
        final int[] elapsed = {0};
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            if (!player.isOnline() || elapsed[0] >= 1200) {
                task.cancel();
                return;
            }
            Location center = player.getLocation().add(0, 0.9, 0);
            player.getWorld().spawnParticle(Particle.FLAME, center, 8, 0.45, 0.65, 0.45, 0.015);
            elapsed[0] += 5;
        }, 0L, 5L);
    }

    private void wrathDarkPulse(Location origin) {
        World world = origin.getWorld();
        if (world == null) return;
        Location center = origin.clone().add(0, 1, 0);
        Particle.DustOptions black = new Particle.DustOptions(Color.fromRGB(18, 12, 28), 1.8f);
        Particle.DustOptions purple = new Particle.DustOptions(Color.fromRGB(145, 35, 220), 1.5f);
        for (int i = 0; i < 96; i++) {
            double angle = Math.PI * 2 * i / 48.0;
            double radius = 0.45 + (i % 3) * 0.22;
            Location point = center.clone().add(Math.cos(angle) * radius, (i % 8) * 0.22 - 0.7, Math.sin(angle) * radius);
            world.spawnParticle(Particle.DUST, point, 1, 0.04, 0.05, 0.04, 0,
                    (i % 2 == 0) ? black : purple);
        }
        world.spawnParticle(Particle.SMOKE, center, 28, 0.55, 0.8, 0.55, 0.025);
    }

    private void swapWithTarget(Player p) {
        Entity target=findProjectile(p,16);
        if(target==null) target=findTarget(p,16);
        if(target==null) { noTarget(p); return; }
        Location from=p.getLocation(), to=target.getLocation().clone();
        if(target instanceof Player other) {
            other.teleport(from); p.teleport(to);
        } else {
            p.teleport(to);
        }
        wrathDarkPulse(from);
        wrathDarkPulse(to);
    }

    private Entity findProjectile(Player p,double range) {
        Vector dir=p.getEyeLocation().getDirection().normalize();
        return p.getWorld().getNearbyEntities(p.getEyeLocation(),range,range,range).stream()
                .filter(e->e instanceof Projectile)
                .filter(e->{Vector v=e.getLocation().toVector().subtract(p.getEyeLocation().toVector()); return v.lengthSquared()>0 && v.normalize().dot(dir)>.965;})
                .min(Comparator.comparingDouble(e->e.getLocation().distanceSquared(p.getLocation()))).orElse(null);
    }

    private Player findTarget(Player p,double range) {
        Vector dir=p.getEyeLocation().getDirection().normalize();
        return p.getWorld().getNearbyPlayers(p.getLocation(),range).stream().filter(t->!t.equals(p))
                .filter(t->{Vector v=t.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector()); return v.lengthSquared()>0 && v.normalize().dot(dir)>.92;})
                .min(Comparator.comparingDouble(t->t.getLocation().distanceSquared(p.getLocation())))
                .orElseGet(()->p.getWorld().getNearbyPlayers(p.getLocation(),range).stream().filter(t->!t.equals(p))
                        .min(Comparator.comparingDouble(t->t.getLocation().distanceSquared(p.getLocation()))).orElse(null));
    }

    private void copyEffect(Player p,Player target) {
        Set<PotionEffectType> positive=Set.of(PotionEffectType.REGENERATION,PotionEffectType.SPEED,PotionEffectType.STRENGTH,
                PotionEffectType.RESISTANCE,PotionEffectType.ABSORPTION,PotionEffectType.HASTE,PotionEffectType.FIRE_RESISTANCE,
                PotionEffectType.JUMP_BOOST,PotionEffectType.NIGHT_VISION,PotionEffectType.WATER_BREATHING,PotionEffectType.INVISIBILITY);
        target.getActivePotionEffects().stream().filter(effect->positive.contains(effect.getType())).findFirst().ifPresentOrElse(
                effect->p.addPotionEffect(new PotionEffect(effect.getType(),Math.min(effect.getDuration(),200),effect.getAmplifier())),
                ()->p.sendMessage(msg("&7Dein Ziel hat keinen kopierbaren positiven Effekt.")));
    }

    private void pullTarget(Player p,Player t) {
        Vector v=p.getLocation().toVector().subtract(t.getLocation().toVector()).normalize().multiply(1.35);
        v.setY(.25); t.setVelocity(v);
    }

    private void affectNearby(Player p,double radius,PotionEffect effect) {
        for(Player t:p.getWorld().getNearbyPlayers(p.getLocation(),radius)) if(!t.equals(p)) t.addPotionEffect(effect);
    }

    private void noTarget(Player p) { p.sendMessage(msg("&cKein passendes Ziel in Reichweite.")); }

    private boolean isMatchingSymbolBundle(ItemStack item, Sin sin) {
        if (item == null || !item.hasItemMeta()) return false;
        String raw = item.getItemMeta().getPersistentDataContainer().get(bundleKey, PersistentDataType.STRING);
        return raw != null && Sin.parse(raw) == sin;
    }

    private String abilityName(Sin sin, int slot) {
        return switch (sin) {
            case WRATH -> switch(slot) { case 1 -> "Raumtausch"; case 2 -> "Unsichtbarkeit"; default -> "Zorn-Modus"; };
            case GLUTTONY -> switch(slot) { case 1 -> "Verschlingen"; case 2 -> "Unersättlich"; default -> "Fressrausch"; };
            case GREED -> switch(slot) { case 1 -> "Gieriger Blick"; case 2 -> "Goldene Rüstung"; default -> "Gieriger Sprint"; };
            case ENVY -> switch(slot) { case 1 -> "Nachahmung"; case 2 -> "Spiegelbild"; default -> "Eifersucht"; };
            case PRIDE -> switch(slot) { case 1 -> "Königliche Aura"; case 2 -> "Überlegenheit"; default -> "Königsschlag"; };
            case LUST -> switch(slot) { case 1 -> "Anziehung"; case 2 -> "Betörung"; default -> "Verführung"; };
            case SLOTH -> switch(slot) { case 1 -> "Zeitlupe"; case 2 -> "Tiefenruhe"; default -> "Stillstand"; };
        };
    }

    private String abilityDescription(Sin sin, int slot) {
        return switch (sin) {
            case WRATH -> switch (slot) {
                case 1 -> "Tauscht Position mit anvisiertem Spieler/Projektil (16 Blöcke).";
                case 2 -> "Macht den Skin 60 Sekunden unsichtbar; Rüstung und gehaltene Items bleiben sichtbar.";
                default -> "Erhält 60 Sekunden Stärke IV und 10 goldene Extraherzen.";
            };
            case GLUTTONY -> switch (slot) {
                case 1 -> "Erhält 60 Sekunden Regeneration II.";
                case 2 -> "Heilt 2 Herzen und erhält 60 Sekunden Resistenz II.";
                default -> "Erhält 60 Sekunden Stärke I und Eile II.";
            };
            case GREED -> switch (slot) {
                case 1 -> "Markiert den anvisierten Gegner und schwächt ihn.";
                case 2 -> "Erhält 60 Sekunden Resistenz II und Stärke I.";
                default -> "Erhält 60 Sekunden Absorption II und Tempo II.";
            };
            case ENVY -> switch (slot) {
                case 1 -> "Kopiert einen positiven Effekt des anvisierten Gegners.";
                case 2 -> "Erhält 60 Sekunden Unsichtbarkeit und Tempo II.";
                default -> "Markiert und verlangsamt den anvisierten Gegner.";
            };
            case PRIDE -> switch (slot) {
                case 1 -> "Erhält 60 Sekunden Resistenz II.";
                case 2 -> "Verlangsamt Gegner im Umkreis von 6 Blöcken für 60 Sekunden.";
                default -> "Erhält 60 Sekunden Stärke III.";
            };
            case LUST -> switch (slot) {
                case 1 -> "Zieht den anvisierten Gegner zu dir.";
                case 2 -> "Verlangsamt Gegner im Umkreis von 6 Blöcken.";
                default -> "Erhält 60 Sekunden Tempo III und Stärke I.";
            };
            case SLOTH -> switch (slot) {
                case 1 -> "Verlangsamt Gegner im Umkreis von 7 Blöcken stark für 60 Sekunden.";
                case 2 -> "Erhält 60 Sekunden Regeneration II und Resistenz II.";
                default -> "Hält einen anvisierten Gegner 60 Sekunden stark auf.";
            };
        };
    }

    private void playAscension(Player p, Sin sin) {
        Location center = p.getLocation().clone().add(0, 0.1, 0);
        World world = p.getWorld();
        world.playSound(center, Sound.ITEM_TOTEM_USE, 1.4f, 0.8f + (float)(sin.ordinal() * 0.08));
        world.playSound(center, sin.sound, 1.2f, 0.75f);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, center.clone().add(0, 1, 0), 180, 0.65, 1.0, 0.65, 0.22);
        spawnSinParticle(world, sin, center.clone().add(0, 1, 0), 120, 0.8, 1.0, 0.8);
        p.getWorld().strikeLightningEffect(center); // visual-only flash; no damage
        for (int tick = 0; tick <= 40; tick += 2) {
            final int t = tick;
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (!p.isOnline()) return;
                Location c = p.getLocation().clone().add(0, 1, 0);
                double radius = 0.7 + (t / 40.0) * 2.8;
                for (int i = 0; i < 48; i++) {
                    double angle = (Math.PI * 2 * i / 48.0) + t * 0.08;
                    double y = Math.sin(angle * 2 + t * 0.05) * 1.1;
                    Location point = c.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
                    spawnSinParticle(world, sin, point, 2, 0.04, 0.04, 0.04);
                }
                world.spawnParticle(Particle.TOTEM_OF_UNDYING, c, 18, radius * 0.35, 0.8, radius * 0.35, 0.08);
            }, tick);
        }
    }

    private void spawnSinParticle(World world, Sin sin, Location location, int count, double x, double y, double z) {
        if (sin == Sin.GREED) {
            world.spawnParticle(Particle.DUST, location, count, x, y, z, 0,
                    new Particle.DustOptions(Color.fromRGB(255, 215, 0), 1.5f));
        } else {
            world.spawnParticle(sin.particle, location, count, x, y, z, 0.08);
        }
    }

    private void pulse(Player p,Sin sin) {
        spawnSinParticle(p.getWorld(), sin, p.getLocation().add(0,1,0), 35, .5, .7, .5);
        p.getWorld().playSound(p.getLocation(),sin.sound,1f,1f);
    }


    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd=command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("glaskuppel") || cmd.equals("glasskuppel")) {
            if (args.length==1) return List.of("give", "remove").stream().filter(v -> v.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            if (args.length==2 && args[0].equalsIgnoreCase("give")) {
                String prefix=args[1].toLowerCase(Locale.ROOT);
                return java.util.stream.Stream.concat(Bukkit.getOnlinePlayers().stream().map(Player::getName), java.util.stream.Stream.of("@a"))
                        .filter(n->n.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted().toList();
            }
            return List.of();
        }
        if (args.length==1) {
            List<String> choices=switch(cmd) {
                case "heart" -> List.of("set","give","remove");
                case "sinheart" -> List.of("give","set","remove");
                case "sinbundle" -> List.of("give");
                case "symbol" -> List.of("reset");
                case "unban" -> { List<String> n=new ArrayList<>(Bukkit.getBanList(BanList.Type.NAME).getBanEntries().stream().map(entry->entry.getTarget()).toList()); n.add("all"); yield n; }
                default -> List.of();
            };
            String prefix=args[0].toLowerCase(Locale.ROOT);
            return choices.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args.length==2 && Set.of("heart","sinheart","sinbundle","symbol").contains(cmd)) {
            String prefix=args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(n->n.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted().toList();
        }
        if (args.length==3 && (cmd.equals("sinheart")||cmd.equals("sinbundle"))) {
            String prefix=args[2].toLowerCase(Locale.ROOT);
            return Arrays.stream(Sin.values()).map(s->s.name().toLowerCase(Locale.ROOT))
                    .filter(n->n.startsWith(prefix)).toList();
        }
        if (args.length==3 && cmd.equals("heart")) return List.of("0","1","2");
        return List.of();
    }

    @EventHandler public void onDamage(EntityDamageByEntityEvent e) {
        if(!(e.getDamager() instanceof Player p)) return;
        if(symbols.get(p.getUniqueId())==Sin.GLUTTONY && p.getNoDamageTicks()<=0) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,50,0));
        }
    }
}