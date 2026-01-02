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
                "death_time BIGINT DEFAULT 0, " +
                "ai_mode VARCHAR(20) DEFAULT 'PASSIVE', " +
                "points_available INTEGER DEFAULT 0, " +
                "stat_health INTEGER DEFAULT 0, " +
                "stat_damage INTEGER DEFAULT 0, " +
                "stat_speed INTEGER DEFAULT 0, " +
                "inventory_data MEDIUMTEXT, " +
                "equipment_data MEDIUMTEXT, " +
                "cooldowns_data TEXT" +
                ");";

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(query);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to create database table", e);
        }
    }

    @Override
    public void shutdown() {
        if (dataSource != null) {
            dataSource.close();
        }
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
                String petId = rs.getString("pet_id");
                String name = rs.getString("name");
                int level = rs.getInt("level");
                double exp = rs.getDouble("exp");
                long expeditionEnd = rs.getLong("expedition_end");
                long deathTime = rs.getLong("death_time");
                PetAiMode aiMode = PetAiMode.valueOf(rs.getString("ai_mode"));
                int availablePoints = rs.getInt("points_available");
                int statHealth = rs.getInt("stat_health");
                int statDamage = rs.getInt("stat_damage");
                int statSpeed = rs.getInt("stat_speed");

                Map<String, Long> cooldowns = parseCooldowns(rs.getString("cooldowns_data"));

                PetData data = new PetData(ownerId, petId, name, level, exp,
                        expeditionEnd, deathTime, aiMode, availablePoints,
                        statHealth, statDamage, statSpeed, cooldowns);

                String invData = rs.getString("inventory_data");
                if (invData != null && !invData.isEmpty()) {
                    data.setInventoryPages(parseInventoryPages(invData));
                }

                String equipData = rs.getString("equipment_data");
                if (equipData != null && !equipData.isEmpty()) {
                    data.setEquipment(parseEquipment(equipData));
                }

                list.add(data);
            }

        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load pets from SQL", e);
        }
        return list;
    }

    @Override
    public void saveAll(Map<UUID, List<PetData>> cache) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);

            String deleteSql = "DELETE FROM player_pets WHERE owner_uuid = ?";
            try (PreparedStatement delStmt = conn.prepareStatement(deleteSql)) {
                for (UUID uuid : cache.keySet()) {
                    delStmt.setString(1, uuid.toString());
                    delStmt.addBatch();
                }
                delStmt.executeBatch();
            }

            String insertSql = "INSERT INTO player_pets (" +
                    "owner_uuid, pet_id, name, level, exp, expedition_end, death_time, ai_mode, " +
                    "points_available, stat_health, stat_damage, stat_speed, " +
                    "inventory_data, equipment_data, cooldowns_data) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";

            try (PreparedStatement insStmt = conn.prepareStatement(insertSql)) {
                for (List<PetData> pets : cache.values()) {
                    for (PetData pet : pets) {
                        insStmt.setString(1, pet.getOwnerUuid().toString());
                        insStmt.setString(2, pet.getPetId());
                        insStmt.setString(3, pet.getPetName());
                        insStmt.setInt(4, pet.getLevel());
                        insStmt.setDouble(5, pet.getCurrentExp());
                        insStmt.setLong(6, pet.getExpeditionEndTime());
                        insStmt.setLong(7, pet.getDeathTime());
                        insStmt.setString(8, pet.getAiMode().name());
                        insStmt.setInt(9, pet.getAvailablePoints());
                        insStmt.setInt(10, pet.getStatHealth());
                        insStmt.setInt(11, pet.getStatDamage());
                        insStmt.setInt(12, pet.getStatSpeed());
                        insStmt.setString(13, encodeInventoryPages(pet.getInventoryPages()));
                        insStmt.setString(14, encodeEquipment(pet.getEquipment()));
                        insStmt.setString(15, encodeCooldowns(pet.getSkillCooldowns()));
                        insStmt.addBatch();
                    }
                }
                insStmt.executeBatch();
            }

            conn.commit();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save pets to SQL", e);
        }
    }

    @Override public void savePet(PetData petData) {}
    @Override public void deletePet(PetData petData) {}

    // --- Helpers ---
    private String encodeInventoryPages(Map<Integer, ItemStack[]> pages) {
        StringBuilder sb = new StringBuilder();
        pages.forEach((page, items) -> sb.append(page).append("::").append(InventorySerializer.toBase64(items)).append("||"));
        return sb.toString();
    }

    private Map<Integer, ItemStack[]> parseInventoryPages(String data) {
        Map<Integer, ItemStack[]> map = new HashMap<>();
        if (data == null || data.isEmpty()) return map;
        for (String part : data.split("\\|\\|")) {
            String[] split = part.split("::");
            if (split.length == 2) {
                try { map.put(Integer.parseInt(split[0]), InventorySerializer.fromBase64(split[1])); } catch (Exception ignored) {}
            }
        }
        return map;
    }

    private String encodeEquipment(Map<Integer, ItemStack> equipment) {
        StringBuilder sb = new StringBuilder();
        equipment.forEach((slot, item) -> sb.append(slot).append("::").append(InventorySerializer.itemToBase64(item)).append("||"));
        return sb.toString();
    }

    private Map<Integer, ItemStack> parseEquipment(String data) {
        Map<Integer, ItemStack> map = new HashMap<>();
        if (data == null || data.isEmpty()) return map;
        for (String part : data.split("\\|\\|")) {
            String[] split = part.split("::");
            if (split.length == 2) {
                try { map.put(Integer.parseInt(split[0]), InventorySerializer.itemFromBase64(split[1])); } catch (Exception ignored) {}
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