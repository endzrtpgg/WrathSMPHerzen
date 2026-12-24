package de.wrathsmp.herzen;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.BanList;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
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

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class WrathSMPHerzen extends JavaPlugin implements Listener {
    private static final String RED_GLYPH = "\uE000";
    private static final String GRAY_GLYPH = "\uE002";
    private final Map<UUID, Integer> hearts = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, String> lastNames = new HashMap<>();
    private final Map<UUID, Sin> sinHearts = new HashMap<>();
    private final Map<UUID, Sin> symbols = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Set<UUID> hiddenPlayers = new HashSet<>();
    private File dataFile;
    private YamlConfiguration data;
    private NamespacedKey bundleKey;

    private enum Sin {
        WRATH("Wrath", "Zorn", "Lila", NamedTextColor.LIGHT_PURPLE, Material.PURPLE_BUNDLE, Sound.ITEM_FIRECHARGE_USE, Particle.FLAME),
        GLUTTONY("Gluttony", "Völlerei", "Orange", NamedTextColor.GOLD, Material.ORANGE_BUNDLE, Sound.ENTITY_PLAYER_BURP, Particle.FLAME),
        GREED("Greed", "Gier", "Gold", NamedTextColor.YELLOW, Material.YELLOW_BUNDLE, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, Particle.TOTEM_OF_UNDYING),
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
        loadData();
        getServer().getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) {
            initialize(p); updateDisplay(p); sendPack(p);
        }
        getLogger().info("WrathSMPHerzen mit sieben Sünden wurde aktiviert.");
    }

    @Override public void onDisable() { saveData(); }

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
        initialize(e.getPlayer()); updateDisplay(e.getPlayer()); sendPack(e.getPlayer()); saveData();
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
            "https://raw.githubusercontent.com/endzrtpgg/WrathSMPHerzen/main/WrathSMPHerzen-ResourcePack.zip?v=heart-fix-4";

    private void sendPack(Player p) {
        // The pack is hosted with the plugin project; server owners do not install a second pack.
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
        meta.lore(List.of(Component.text("Zeichen für "+sin.german,NamedTextColor.GRAY),
                Component.text("Benötigt das passende Sündenherz.",NamedTextColor.DARK_GRAY)));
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
        item.setAmount(item.getAmount()-1);
        p.sendMessage(msg("&dDu bist zum Symbol von "+bundle.english+" aufgestiegen! Die Fähigkeiten sind jetzt freigeschaltet."));
        pulse(p,bundle); saveData();
    }

    @EventHandler public void onInteract(PlayerInteractEvent e) {
        if(e.getHand()!=EquipmentSlot.HAND) return;
        Player p=e.getPlayer();
        if(e.getAction().isRightClick()) {
            ItemStack held=p.getInventory().getItemInMainHand();
            if(held.getType().name().endsWith("_BUNDLE") && held.hasItemMeta()
                    && held.getItemMeta().getPersistentDataContainer().has(bundleKey,PersistentDataType.STRING)) {
                e.setCancelled(true); tryAscend(p,held); return;
            }
        }
        Sin sin=symbols.get(p.getUniqueId());
        if(sin==null) return;
        if(e.getAction().isRightClick()) {
            e.setCancelled(true);
            if(p.isSneaking()) useAbility(p,sin,3); else useAbility(p,sin,1);
        } else if(e.getAction().isLeftClick()) {
            e.setCancelled(true); useAbility(p,sin,2);
        }
    }

    private void useAbility(Player p,Sin sin,int slot) {
        String key=p.getUniqueId()+":"+sin.name()+":"+slot;
        long now=System.currentTimeMillis(), until=cooldowns.getOrDefault(key,0L);
        if(now<until) { p.sendActionBar(Component.text("Abklingzeit: "+((until-now+999)/1000)+"s",NamedTextColor.RED)); return; }
        int cd=getConfig().getInt("abilities.cooldown-seconds",30);
        cooldowns.put(key,now+cd*1000L);
        pulse(p,sin);
        switch(sin) {
            case WRATH -> {
                if(slot==1) swapWithTarget(p);
                if(slot==2) wrathVeil(p);
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,160,1)); p.sendMessage(msg("&5Dein Zorn entfesselt sich!")); }
            }
            case GLUTTONY -> {
                if(slot==1) p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,160,1));
                if(slot==2) { p.setHealth(Math.min(p.getMaxHealth(),p.getHealth()+4)); p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,100,1)); }
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,120,0)); p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE,120,1)); }
            }
            case GREED -> {
                if(slot==1) { Player t=findTarget(p,12); if(t!=null) { t.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,160,0)); t.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,100,0)); } else noTarget(p); }
                if(slot==2) { p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,160,1)); p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,100,0)); }
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,200,1)); p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,100,1)); }
            }
            case ENVY -> {
                if(slot==1) { Player t=findTarget(p,12); if(t==null) noTarget(p); else copyEffect(p,t); }
                if(slot==2) { p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,80,0)); p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,80,1)); }
                if(slot==3) { Player t=findTarget(p,16); if(t==null) noTarget(p); else { t.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,200,0)); t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,100,1)); } }
            }
            case PRIDE -> {
                if(slot==1) p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,200,1));
                if(slot==2) affectNearby(p,6,new PotionEffect(PotionEffectType.SLOWNESS,100,1));
                if(slot==3) p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,100,2));
            }
            case LUST -> {
                if(slot==1) { Player t=findTarget(p,14); if(t==null) noTarget(p); else pullTarget(p,t); }
                if(slot==2) affectNearby(p,6,new PotionEffect(PotionEffectType.SLOWNESS,100,0));
                if(slot==3) { p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,160,2)); p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,100,0)); }
            }
            case SLOTH -> {
                if(slot==1) affectNearby(p,7,new PotionEffect(PotionEffectType.SLOWNESS,120,2));
                if(slot==2) { p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,160,1)); p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,160,1)); }
                if(slot==3) { Player t=findTarget(p,14); if(t==null) noTarget(p); else { t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,120,5)); t.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST,120,250)); } }
            }
        }
    }

    private void wrathVeil(Player p) {
        for(Player viewer:Bukkit.getOnlinePlayers()) if(!viewer.equals(p)) {
            if(viewer.getWorld().equals(p.getWorld()) && viewer.getLocation().distanceSquared(p.getLocation())<=100)
                viewer.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,100,0));
            viewer.hidePlayer(this,p);
        }
        hiddenPlayers.add(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(this,()->{
            for(Player viewer:Bukkit.getOnlinePlayers()) viewer.showPlayer(this,p);
            hiddenPlayers.remove(p.getUniqueId());
        },100L);
        p.sendMessage(msg("&5Du bist für kurze Zeit verborgen."));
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
        p.getWorld().spawnParticle(Particle.PORTAL,from.add(0,1,0),30,.4,.6,.4,.1);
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

    private void pulse(Player p,Sin sin) {
        p.getWorld().spawnParticle(sin.particle,p.getLocation().add(0,1,0),35,.5,.7,.5,.04);
        p.getWorld().playSound(p.getLocation(),sin.sound,1f,1f);
    }

    @EventHandler public void onDamage(EntityDamageByEntityEvent e) {
        if(!(e.getDamager() instanceof Player p)) return;
        if(symbols.get(p.getUniqueId())==Sin.GLUTTONY && p.getNoDamageTicks()<=0) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,50,0));
        }
    }
}