package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.ExpeditionDefinition;
import com.gmail.bobason01.petmanager.model.ExpeditionDefinition.RewardEntry;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class ExpeditionManager {
    private final PetManager plugin;
    private final Map<String, ExpeditionDefinition> destinations = new LinkedHashMap<>();
    private int offerCount = 3;
    private long cancelCooldownSeconds = 120;

    public ExpeditionManager(PetManager plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        destinations.clear();
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("gameplay.expedition");
        long defaultTime = 300;
        double baseExp = 50;
        if (root != null) {
            offerCount = Math.max(1, root.getInt("offer-count", 3));
            cancelCooldownSeconds = Math.max(0L, root.getLong("cancel-cooldown-seconds", 120));
            defaultTime = root.getLong("default-time", 300);
            baseExp = root.getDouble("base-reward-exp", 50);
        } else {
            offerCount = 3;
            cancelCooldownSeconds = 120;
        }

        ConfigurationSection destSec = root != null ? root.getConfigurationSection("destinations") : null;
        if (destSec != null) {
            for (String id : destSec.getKeys(false)) {
                ConfigurationSection sec = destSec.getConfigurationSection(id);
                if (sec == null) continue;

                Material icon = Material.matchMaterial(sec.getString("icon", "MAP"));
                if (icon == null) icon = Material.MAP;

                List<RewardEntry> rewards = new ArrayList<>();
                List<Map<?, ?>> rewardMaps = sec.getMapList("rewards");
                for (Map<?, ?> map : rewardMaps) {
                    RewardEntry entry = parseReward(map);
                    if (entry != null) rewards.add(entry);
                }

                ExpeditionDefinition def = new ExpeditionDefinition(
                        id,
                        sec.getString("display-name", id),
                        sec.getStringList("lore"),
                        icon,
                        sec.getInt("custom-model-data", 0),
                        sec.getLong("duration-seconds", defaultTime),
                        sec.getInt("weight", 10),
                        sec.getInt("min-level", 1),
                        sec.getDouble("reward-exp", baseExp),
                        sec.getDouble("reward-exp-per-level", 5),
                        rewards
                );
                destinations.put(id, def);
            }
        }

        if (destinations.isEmpty()) {
            plugin.getLogger().warning("No expedition destinations in config — loading built-in defaults.");
            loadBuiltInDefaults(defaultTime, baseExp);
        }
        plugin.getLogger().info("Loaded " + destinations.size() + " expedition destinations.");
    }

    private void loadBuiltInDefaults(long defaultTime, double baseExp) {
        putDefault("forest", "&a숲 원정", Material.OAK_SAPLING, 180, 40, 1, baseExp, 3,
                r(Material.BONE, 3, 5, 70, true), r(Material.APPLE, 2, 2, 40, false));
        putDefault("plains", "&e평원 원정", Material.WHEAT, 200, 38, 1, baseExp, 3,
                r(Material.WHEAT, 4, 8, 70, true), r(Material.BREAD, 2, 2, 40, false));
        putDefault("beach", "&b해변 원정", Material.KELP, 210, 34, 1, baseExp + 5, 3,
                r(Material.SAND, 8, 16, 75, true), r(Material.PRISMARINE_SHARD, 1, 3, 25, false));
        putDefault("village", "&6마을 원정", Material.EMERALD, 220, 32, 1, baseExp + 8, 3,
                r(Material.BREAD, 2, 4, 70, true), r(Material.EMERALD, 1, 1, 20, false));
        putDefault("cave", "&8동굴 원정", Material.COBBLESTONE, 240, 30, 2, baseExp + 10, 3,
                r(Material.COBBLESTONE, 10, 20, 80, true), r(Material.COAL, 2, 6, 45, false));
        putDefault("swamp", "&2습지 원정", Material.LILY_PAD, 250, 28, 2, baseExp + 10, 3,
                r(Material.SLIME_BALL, 1, 3, 55, true), r(Material.LILY_PAD, 2, 5, 40, false));
        putDefault("river", "&9강가 원정", Material.FISHING_ROD, 260, 24, 2, baseExp + 8, 3,
                r(Material.COD, 1, 3, 60, true), r(Material.SALMON, 1, 2, 35, false));
        putDefault("mine", "&7광산 원정", Material.IRON_PICKAXE, defaultTime, 26, 3, baseExp + 10, 4,
                r(Material.IRON_INGOT, 1, 3, 35, false), r(Material.DIAMOND, 1, 1, 5, false));
        putDefault("desert", "&e사막 원정", Material.DEAD_BUSH, 280, 24, 3, baseExp + 12, 4,
                r(Material.SAND, 12, 24, 80, true), r(Material.GOLD_NUGGET, 2, 6, 22, false));
        putDefault("jungle", "&2정글 원정", Material.COCOA_BEANS, 300, 22, 4, baseExp + 15, 4,
                r(Material.BAMBOO, 4, 10, 70, true), r(Material.COCOA_BEANS, 2, 6, 45, false));
        putDefault("mountain", "&b산악 원정", Material.STONE, 360, 20, 5, baseExp + 40, 6,
                r(Material.COAL, 6, 12, 75, true), r(Material.DIAMOND, 1, 1, 8, false));
        putDefault("snow", "&f설원 원정", Material.SNOWBALL, 340, 18, 5, baseExp + 35, 5,
                r(Material.SNOWBALL, 8, 16, 80, true), r(Material.ICE, 2, 6, 40, false));
        putDefault("ruins", "&5폐허 원정", Material.MOSSY_COBBLESTONE, 380, 16, 6, baseExp + 50, 5,
                r(Material.EXPERIENCE_BOTTLE, 2, 4, 55, true), r(Material.EMERALD, 1, 2, 25, false));
        putDefault("mesa", "&6악지 원정", Material.RED_SAND, 350, 15, 6, baseExp + 45, 5,
                r(Material.RED_SAND, 10, 20, 80, true), r(Material.GOLD_INGOT, 1, 2, 18, false));
        putDefault("mushroom", "&d버섯섬 원정", Material.RED_MUSHROOM, 320, 14, 7, baseExp + 55, 5,
                r(Material.RED_MUSHROOM, 3, 6, 70, true), r(Material.BROWN_MUSHROOM, 3, 6, 70, false));
        putDefault("ocean", "&3심해 원정", Material.HEART_OF_THE_SEA, 400, 12, 8, baseExp + 70, 6,
                r(Material.PRISMARINE_CRYSTALS, 2, 5, 50, true), r(Material.HEART_OF_THE_SEA, 1, 1, 3, false));
        putDefault("dungeon", "&c던전 원정", Material.IRON_SWORD, 540, 9, 10, baseExp + 90, 8,
                r(Material.BONE, 5, 10, 80, true), r(Material.DIAMOND, 1, 2, 15, false));
        putDefault("nether", "&c네더 원정", Material.NETHERRACK, 480, 10, 10, baseExp + 100, 8,
                r(Material.NETHERRACK, 12, 24, 80, true), r(Material.QUARTZ, 2, 6, 40, false));
        putDefault("fortress", "&4요새 원정", Material.NETHER_BRICK, 520, 8, 12, baseExp + 120, 9,
                r(Material.NETHER_BRICK, 6, 12, 70, true), r(Material.BLAZE_ROD, 1, 2, 20, false));
        putDefault("end", "&5엔드 원정", Material.ENDER_PEARL, 600, 6, 15, baseExp + 150, 10,
                r(Material.ENDER_PEARL, 1, 3, 55, true), r(Material.CHORUS_FRUIT, 2, 5, 40, false));
        putDefault("stronghold", "&8지하요새 원정", Material.END_PORTAL_FRAME, 660, 5, 18, baseExp + 170, 12,
                r(Material.IRON_INGOT, 3, 8, 60, true), r(Material.DIAMOND, 1, 2, 20, false));
    }

    private void putDefault(String id, String name, Material icon, long duration, int weight,
                            int minLevel, double exp, double expPerLevel, RewardEntry... rewards) {
        destinations.put(id, new ExpeditionDefinition(
                id, name, List.of(), icon, 0, duration, weight, minLevel, exp, expPerLevel, List.of(rewards)));
    }

    private static RewardEntry r(Material mat, int min, int max, double chance, boolean guaranteed) {
        return new RewardEntry(mat, min, max, chance, guaranteed, null, List.of(), 0);
    }

    private RewardEntry parseReward(Map<?, ?> map) {
        Object matObj = map.get("material");
        if (matObj == null) return null;
        Material material = Material.matchMaterial(String.valueOf(matObj));
        if (material == null || material.isAir()) return null;

        int amount = asInt(map.get("amount"), 1);
        int amountMax = asInt(map.get("amount-max"), amount);
        double chance = asDouble(map.get("chance"), 100);
        boolean guaranteed = asBoolean(map.get("guaranteed"), false);
        String name = map.get("name") != null ? String.valueOf(map.get("name")) : null;
        int cmd = asInt(map.get("custom-model-data"), 0);

        List<String> lore = new ArrayList<>();
        Object loreObj = map.get("lore");
        if (loreObj instanceof List<?> list) {
            for (Object line : list) lore.add(String.valueOf(line));
        }

        return new RewardEntry(material, amount, amountMax, chance, guaranteed, name, lore, cmd);
    }

    private static int asInt(Object value, int def) {
        if (value instanceof Number n) return n.intValue();
        if (value != null) {
            try { return Integer.parseInt(String.valueOf(value)); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    private static double asDouble(Object value, double def) {
        if (value instanceof Number n) return n.doubleValue();
        if (value != null) {
            try { return Double.parseDouble(String.valueOf(value)); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    private static boolean asBoolean(Object value, boolean def) {
        if (value instanceof Boolean b) return b;
        if (value != null) return Boolean.parseBoolean(String.valueOf(value));
        return def;
    }

    public ExpeditionDefinition getDestination(String id) {
        return id == null ? null : destinations.get(id);
    }

    public Map<String, ExpeditionDefinition> getDestinations() {
        return Collections.unmodifiableMap(destinations);
    }

    public long getCancelCooldownSeconds() {
        return cancelCooldownSeconds;
    }

    public boolean isOnCancelCooldown(PetData data) {
        return data.getExpeditionCooldownUntil() > System.currentTimeMillis();
    }

    public long getCancelCooldownRemainingSeconds(PetData data) {
        long left = data.getExpeditionCooldownUntil() - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 999) / 1000;
    }

    /** Ensure offers exist; rolls new ones only when empty. Returns false if cannot offer. */
    public boolean ensureOffers(Player player, PetData data) {
        if (data.isOnExpedition()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-already");
            return false;
        }
        if (data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-fail-spawned");
            return false;
        }
        if (data.isDead()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-fail-dead");
            return false;
        }
        if (isOnCancelCooldown(data)) {
            plugin.getLocaleManager().sendMessage(player, "expedition-cooldown",
                    getCancelCooldownRemainingSeconds(data));
            return false;
        }
        if (destinations.isEmpty()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-none-available");
            return false;
        }

        List<String> offers = data.getExpeditionOffers();
        if (offers != null && !offers.isEmpty()) {
            offers.removeIf(id -> !destinations.containsKey(id));
            if (!offers.isEmpty()) {
                if (offers.size() < offerCount && offers.size() < destinations.size()) {
                    topUpOffers(offers, data.getLevel());
                    data.setExpeditionOffers(offers);
                    plugin.getPetStorageManager().saveUserData(player.getUniqueId());
                } else {
                    data.setExpeditionOffers(offers);
                }
                return true;
            }
        }

        List<String> rolled = rollOffers(data.getLevel());
        if (rolled.isEmpty()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-none-available");
            return false;
        }
        data.setExpeditionOffers(rolled);
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());
        return true;
    }

    public int getOfferCount() {
        return offerCount;
    }

    /** Prefer level-eligible destinations, then fill remaining slots with locked teasers. */
    private List<String> rollOffers(int petLevel) {
        List<ExpeditionDefinition> eligible = new ArrayList<>();
        List<ExpeditionDefinition> locked = new ArrayList<>();
        for (ExpeditionDefinition def : destinations.values()) {
            if (petLevel >= def.getMinLevel()) eligible.add(def);
            else locked.add(def);
        }

        List<String> result = new ArrayList<>(offerCount);
        weightedPickInto(result, eligible, offerCount);
        if (result.size() < offerCount) {
            weightedPickInto(result, locked, offerCount - result.size());
        }
        return result;
    }

    private void topUpOffers(List<String> offers, int petLevel) {
        int need = Math.min(offerCount, destinations.size()) - offers.size();
        if (need <= 0) return;

        List<ExpeditionDefinition> eligible = new ArrayList<>();
        List<ExpeditionDefinition> locked = new ArrayList<>();
        for (ExpeditionDefinition def : destinations.values()) {
            if (offers.contains(def.getId())) continue;
            if (petLevel >= def.getMinLevel()) eligible.add(def);
            else locked.add(def);
        }
        weightedPickInto(offers, eligible, need);
        need = Math.min(offerCount, destinations.size()) - offers.size();
        if (need > 0) weightedPickInto(offers, locked, need);
    }

    private void weightedPickInto(List<String> out, List<ExpeditionDefinition> pool, int count) {
        if (count <= 0 || pool.isEmpty()) return;
        List<ExpeditionDefinition> remaining = new ArrayList<>(pool);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int picks = Math.min(count, remaining.size());
        for (int i = 0; i < picks; i++) {
            int totalWeight = 0;
            for (ExpeditionDefinition def : remaining) totalWeight += def.getWeight();
            if (totalWeight <= 0) break;

            int roll = rng.nextInt(totalWeight);
            int cursor = 0;
            ExpeditionDefinition picked = remaining.get(remaining.size() - 1);
            for (ExpeditionDefinition def : remaining) {
                cursor += def.getWeight();
                if (roll < cursor) {
                    picked = def;
                    break;
                }
            }
            out.add(picked.getId());
            remaining.remove(picked);
        }
    }

    public void sendExpedition(Player player, PetData data, String destinationId) {
        if (data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-fail-spawned");
            return;
        }
        if (data.isOnExpedition()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-already");
            return;
        }
        if (data.isDead()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-fail-dead");
            return;
        }
        if (isOnCancelCooldown(data)) {
            plugin.getLocaleManager().sendMessage(player, "expedition-cooldown",
                    getCancelCooldownRemainingSeconds(data));
            return;
        }

        ExpeditionDefinition def = getDestination(destinationId);
        if (def == null) {
            plugin.getLocaleManager().sendMessage(player, "expedition-invalid");
            return;
        }
        if (data.getLevel() < def.getMinLevel()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-level-required", def.getMinLevel());
            return;
        }

        List<String> offers = data.getExpeditionOffers();
        if (offers == null || !offers.contains(destinationId)) {
            plugin.getLocaleManager().sendMessage(player, "expedition-invalid");
            return;
        }

        long duration = def.getDurationSeconds();
        data.setExpeditionId(def.getId());
        data.setExpeditionEndTime(System.currentTimeMillis() + (duration * 1000L));
        data.clearExpeditionOffers();
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());

        String destName = color(def.getDisplayName());
        plugin.getLocaleManager().sendMessage(player, "expedition-start", data.getPetName(), destName, duration);
        player.playSound(player.getLocation(), Sound.ENTITY_HORSE_GALLOP, 1f, 1f);
    }

    public void cancelExpedition(Player player, PetData data) {
        if (!data.isOnExpedition()) return;

        data.setExpeditionEndTime(0);
        data.setExpeditionId(null);
        data.clearExpeditionOffers();
        if (cancelCooldownSeconds > 0) {
            data.setExpeditionCooldownUntil(System.currentTimeMillis() + cancelCooldownSeconds * 1000L);
        }
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());

        plugin.getLocaleManager().sendMessage(player, "expedition-cancel", data.getPetName());
        if (cancelCooldownSeconds > 0) {
            plugin.getLocaleManager().sendMessage(player, "expedition-cooldown-set", cancelCooldownSeconds);
        }
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
    }

    public void claimReward(Player player, PetData data) {
        if (!data.isOnExpedition()) return;

        long timeLeft = data.getExpeditionEndTime() - System.currentTimeMillis();
        if (timeLeft > 0) {
            plugin.getLocaleManager().sendMessage(player, "expedition-not-finished");
            return;
        }

        ExpeditionDefinition def = getDestination(data.getExpeditionId());
        double exp = def != null
                ? def.getRewardExp() + (data.getLevel() * def.getRewardExpPerLevel())
                : plugin.getConfig().getDouble("gameplay.expedition.base-reward-exp", 50)
                + (data.getLevel() * 5);
        plugin.getPetController().addExp(player, data, exp);

        List<ItemStack> rewards = rollRewards(def);
        int granted = 0;
        for (ItemStack reward : rewards) {
            if (addItemToPet(data, reward)) granted++;
            else {
                HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(reward);
                if (!leftover.isEmpty()) {
                    leftover.values().forEach(item ->
                            player.getWorld().dropItemNaturally(player.getLocation(), item));
                }
                granted++;
            }
        }

        String destName = def != null ? color(def.getDisplayName()) : "-";
        data.setExpeditionEndTime(0);
        data.setExpeditionId(null);
        data.clearExpeditionOffers();
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());

        plugin.getLocaleManager().sendMessage(player, "expedition-finish", data.getPetName(), destName, granted);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
    }

    private List<ItemStack> rollRewards(ExpeditionDefinition def) {
        List<ItemStack> result = new ArrayList<>();
        if (def == null || def.getRewards().isEmpty()) {
            result.add(new ItemStack(Material.BONE, 3));
            return result;
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        boolean any = false;
        ItemStack fallback = null;

        for (RewardEntry entry : def.getRewards()) {
            ItemStack stack = createRewardItem(entry, rng);
            if (fallback == null) fallback = stack.clone();
            if (entry.isGuaranteed() || rng.nextDouble(100) < entry.getChance()) {
                result.add(stack);
                any = true;
            }
        }
        if (!any && fallback != null) result.add(fallback);
        return result;
    }

    private ItemStack createRewardItem(RewardEntry entry, ThreadLocalRandom rng) {
        int amount = entry.getAmountMin() == entry.getAmountMax()
                ? entry.getAmountMin()
                : rng.nextInt(entry.getAmountMin(), entry.getAmountMax() + 1);
        ItemStack item = new ItemStack(entry.getMaterial(), amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (entry.getDisplayName() != null && !entry.getDisplayName().isEmpty()) {
                meta.setDisplayName(color(entry.getDisplayName()));
            }
            if (!entry.getLore().isEmpty()) {
                List<String> colored = new ArrayList<>();
                for (String line : entry.getLore()) colored.add(color(line));
                meta.setLore(colored);
            }
            if (entry.getCustomModelData() > 0) meta.setCustomModelData(entry.getCustomModelData());
            item.setItemMeta(meta);
        }
        return item;
    }

    private boolean addItemToPet(PetData data, ItemStack item) {
        ItemStack[] page1 = data.getPageContent(1);
        for (int i = 0; i < page1.length; i++) {
            if (page1[i] == null || page1[i].getType() == Material.AIR) {
                page1[i] = item;
                data.setPageContent(1, page1);
                return true;
            }
        }
        return false;
    }

    public String color(String input) {
        return ChatColor.translateAlternateColorCodes('&', input == null ? "" : input);
    }
}
