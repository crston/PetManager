package com.gmail.bobason01.petmanager.storage;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.utils.InventorySerializer;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.logging.Level;

public class SqlStorage implements PetStorage {
    private static final Map<Integer, String> LEGACY_SLOT_MAP = Map.of(
            10, "HEAD", 11, "LEGS", 19, "CHEST", 20, "FEET",
            15, "NECKLACE", 16, "RING_1", 24, "ARTIFACT", 25, "RING_2"
    );

    private final PetManager plugin;
    private HikariDataSource dataSource;
    private final boolean isMySql;

    public SqlStorage(PetManager plugin, boolean isMySql) {
        this.plugin = plugin;
        this.isMySql = isMySql;
    }

    @Override
    public void initialize() {
        HikariConfig config = new HikariConfig();
        String host = plugin.getConfig().getString("database.host");
        String port = plugin.getConfig().getString("database.port");
        String database = plugin.getConfig().getString("database.database");
        String username = plugin.getConfig().getString("database.username");
        String password = plugin.getConfig().getString("database.password");
        boolean useSsl = plugin.getConfig().getBoolean("database.use-ssl", false);

        if (isMySql) {
            config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database + "?useSSL=" + useSsl + "&autoReconnect=true");
            config.setUsername(username);
            config.setPassword(password);
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        } else {
            File dbFile = new File(plugin.getDataFolder(), "database.db");
            config.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            config.setDriverClassName("org.sqlite.JDBC");
        }
        config.setMaximumPoolSize(10);
        config.setConnectionTimeout(5000);
        this.dataSource = new HikariDataSource(config);
        createTable();
    }

    private void createTable() {
        String autoInc = isMySql ? "AUTO_INCREMENT" : "AUTOINCREMENT";
        String query = "CREATE TABLE IF NOT EXISTS player_pets (" +
                "id INTEGER PRIMARY KEY " + autoInc + ", " +
                "owner_uuid VARCHAR(36) NOT NULL, " +
                "pet_id VARCHAR(64) NOT NULL, " +
                "name VARCHAR(64), " +
                "level INTEGER DEFAULT 1, " +
                "exp DOUBLE DEFAULT 0, " +
                "expedition_end BIGINT DEFAULT 0, " +
                "expedition_id VARCHAR(64), " +
                "expedition_offers TEXT, " +
                "expedition_cooldown BIGINT DEFAULT 0, " +
                "death_time BIGINT DEFAULT 0, " +
                "ai_mode VARCHAR(20) DEFAULT 'DEFENSIVE', " +
                "points_available INTEGER DEFAULT 0, " +
                "stat_health INTEGER DEFAULT 0, " +
                "stat_damage INTEGER DEFAULT 0, " +
                "stat_speed INTEGER DEFAULT 0, " +
                "inventory_data MEDIUMTEXT, " +
                "equipment_data MEDIUMTEXT, " +
                "cooldowns_data TEXT" +
                ");";
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute(query);
            ensureColumn(stmt, "expedition_id", "VARCHAR(64)");
            ensureColumn(stmt, "expedition_offers", "TEXT");
            ensureColumn(stmt, "expedition_cooldown", "BIGINT DEFAULT 0");
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to create database table", e);
        }
    }

    private void ensureColumn(Statement stmt, String column, String type) {
        try {
            stmt.execute("ALTER TABLE player_pets ADD COLUMN " + column + " " + type);
        } catch (SQLException ignored) {
            // Column already exists
        }
    }

    @Override
    public void shutdown() {
        if (dataSource != null) dataSource.close();
    }

    @Override
    public List<PetData> loadPets(UUID ownerId) {
        List<PetData> list = new ArrayList<>();
        String query = "SELECT * FROM player_pets WHERE owner_uuid = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, ownerId.toString());
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                PetAiMode aiMode = PetAiMode.fromString(rs.getString("ai_mode"));
                Map<String, Long> cooldowns = parseCooldowns(rs.getString("cooldowns_data"));
                PetData data = new PetData(
                        ownerId, rs.getString("pet_id"), rs.getString("name"),
                        rs.getInt("level"), rs.getDouble("exp"),
                        rs.getLong("expedition_end"),
                        getStringSafe(rs, "expedition_id"),
                        parseOffers(getStringSafe(rs, "expedition_offers")),
                        getLongSafe(rs, "expedition_cooldown"),
                        rs.getLong("death_time"), aiMode,
                        rs.getInt("points_available"), rs.getInt("stat_health"),
                        rs.getInt("stat_damage"), rs.getInt("stat_speed"), cooldowns);
                String invData = rs.getString("inventory_data");
                if (invData != null && !invData.isEmpty()) data.setInventoryPages(parseInventoryPages(invData));
                String equipData = rs.getString("equipment_data");
                if (equipData != null && !equipData.isEmpty()) data.setEquipment(parseEquipment(equipData));
                list.add(data);
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load pets from SQL", e);
        }
        return list;
    }

    @Override
    public void savePlayer(UUID ownerId, List<PetData> pets) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement del = conn.prepareStatement("DELETE FROM player_pets WHERE owner_uuid = ?")) {
                del.setString(1, ownerId.toString());
                del.executeUpdate();
            }
            insertPets(conn, pets);
            conn.commit();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save player pets to SQL", e);
        }
    }

    @Override
    public void saveAll(Map<UUID, List<PetData>> cache) {
        for (Map.Entry<UUID, List<PetData>> e : cache.entrySet()) {
            savePlayer(e.getKey(), e.getValue());
        }
    }

    @Override
    public void savePet(PetData petData) {
        savePlayer(petData.getOwnerUuid(), plugin.getPetStorageManager().getPets(petData.getOwnerUuid()));
    }

    @Override
    public void deletePet(PetData petData) {
        List<PetData> pets = plugin.getPetStorageManager().getPets(petData.getOwnerUuid());
        pets.remove(petData);
        savePlayer(petData.getOwnerUuid(), pets);
    }

    private void insertPets(Connection conn, List<PetData> pets) throws SQLException {
        if (pets == null || pets.isEmpty()) return;
        String insertSql = "INSERT INTO player_pets (" +
                "owner_uuid, pet_id, name, level, exp, expedition_end, expedition_id, expedition_offers, expedition_cooldown, death_time, ai_mode, " +
                "points_available, stat_health, stat_damage, stat_speed, " +
                "inventory_data, equipment_data, cooldowns_data) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ins = conn.prepareStatement(insertSql)) {
            for (PetData pet : pets) {
                ins.setString(1, pet.getOwnerUuid().toString());
                ins.setString(2, pet.getPetId());
                ins.setString(3, pet.getPetName());
                ins.setInt(4, pet.getLevel());
                ins.setDouble(5, pet.getCurrentExp());
                ins.setLong(6, pet.getExpeditionEndTime());
                ins.setString(7, pet.getExpeditionId());
                ins.setString(8, encodeOffers(pet.getExpeditionOffers()));
                ins.setLong(9, pet.getExpeditionCooldownUntil());
                ins.setLong(10, pet.getDeathTime());
                ins.setString(11, pet.getAiMode().name());
                ins.setInt(12, pet.getAvailablePoints());
                ins.setInt(13, pet.getStatHealth());
                ins.setInt(14, pet.getStatDamage());
                ins.setInt(15, pet.getStatSpeed());
                ins.setString(16, encodeInventoryPages(pet.getInventoryPages()));
                ins.setString(17, encodeEquipment(pet.getEquipment()));
                ins.setString(18, encodeCooldowns(pet.getSkillCooldowns()));
                ins.addBatch();
            }
            ins.executeBatch();
        }
    }

    private String encodeOffers(List<String> offers) {
        if (offers == null || offers.isEmpty()) return "";
        return String.join(",", offers);
    }

    private List<String> parseOffers(String raw) {
        List<String> list = new ArrayList<>();
        if (raw == null || raw.isBlank()) return list;
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) list.add(trimmed);
        }
        return list;
    }

    private String getStringSafe(ResultSet rs, String column) {
        try {
            return rs.getString(column);
        } catch (SQLException e) {
            return null;
        }
    }

    private long getLongSafe(ResultSet rs, String column) {
        try {
            return rs.getLong(column);
        } catch (SQLException e) {
            return 0L;
        }
    }

    private String encodeInventoryPages(Map<Integer, ItemStack[]> pages) {
        StringBuilder sb = new StringBuilder();
        pages.forEach((page, items) -> sb.append(page).append("::").append(InventorySerializer.toBase64(items)).append("||"));
        return sb.toString();
    }

    private Map<Integer, ItemStack[]> parseInventoryPages(String data) {
        Map<Integer, ItemStack[]> map = new HashMap<>();
        if (data == null || data.isEmpty()) return map;
        for (String part : data.split("\\|\\|")) {
            String[] split = part.split("::", 2);
            if (split.length == 2) {
                try {
                    ItemStack[] raw = InventorySerializer.fromBase64(split[1]);
                    ItemStack[] sized = new ItemStack[PetData.BAG_SIZE];
                    if (raw != null) System.arraycopy(raw, 0, sized, 0, Math.min(raw.length, PetData.BAG_SIZE));
                    map.put(Integer.parseInt(split[0]), sized);
                } catch (Exception ignored) {
                }
            }
        }
        return map;
    }

    private String encodeEquipment(Map<String, ItemStack> equipment) {
        StringBuilder sb = new StringBuilder();
        equipment.forEach((slot, item) ->
                sb.append(slot).append("::").append(InventorySerializer.itemToBase64(item)).append("||"));
        return sb.toString();
    }

    private Map<String, ItemStack> parseEquipment(String data) {
        Map<String, ItemStack> map = new HashMap<>();
        if (data == null || data.isEmpty()) return map;
        for (String part : data.split("\\|\\|")) {
            String[] split = part.split("::", 2);
            if (split.length != 2) continue;
            try {
                ItemStack item = InventorySerializer.itemFromBase64(split[1]);
                String key = split[0];
                try {
                    int legacy = Integer.parseInt(key);
                    String mapped = LEGACY_SLOT_MAP.get(legacy);
                    if (mapped != null) map.put(mapped, item);
                } catch (NumberFormatException e) {
                    map.put(key.toUpperCase(Locale.ROOT), item);
                }
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    private String encodeCooldowns(Map<String, Long> cooldowns) {
        StringBuilder sb = new StringBuilder();
        cooldowns.forEach((k, v) -> sb.append(k).append(":").append(v).append(","));
        return sb.toString();
    }

    private Map<String, Long> parseCooldowns(String data) {
        Map<String, Long> map = new HashMap<>();
        if (data == null || data.isEmpty()) return map;
        for (String part : data.split(",")) {
            String[] kv = part.split(":");
            if (kv.length == 2) {
                try { map.put(kv[0], Long.parseLong(kv[1])); } catch (Exception ignored) {}
            }
        }
        return map;
    }
}
