package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class LocaleManager {

    private final PetManager plugin;
    private final Map<String, Map<String, String>> messages = new HashMap<>();
    private final String defaultLocale;

    public LocaleManager(PetManager plugin) {
        this.plugin = plugin;
        this.defaultLocale = plugin.getConfig().getString("system.default-locale", "ko_kr").toLowerCase();
        setupLanguageFolder();
        loadLocales();
    }

    private void setupLanguageFolder() {
        File langFolder = new File(plugin.getDataFolder(), "lang");
        if (!langFolder.exists()) langFolder.mkdirs();
        File defaultFile = new File(langFolder, "lang_" + defaultLocale + ".yml");
        if (!defaultFile.exists()) {
            plugin.saveResource("lang/lang_" + defaultLocale + ".yml", false);
        }
    }

    // public으로 변경하여 외부에서 호출 가능하게 함
    public void loadLocales() {
        messages.clear();
        File langFolder = new File(plugin.getDataFolder(), "lang");
        File[] files = langFolder.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.getName().startsWith("lang_") && file.getName().endsWith(".yml")) {
                String langCode = file.getName().replace("lang_", "").replace(".yml", "").toLowerCase();
                YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
                Map<String, String> langMap = new HashMap<>();
                for (String key : config.getKeys(true)) {
                    if (config.isString(key)) {
                        langMap.put(key, ChatColor.translateAlternateColorCodes('&', config.getString(key)));
                    }
                }
                messages.put(langCode, langMap);
            }
        }
        plugin.getLogger().info("Loaded " + messages.size() + " locales.");
    }

    public String getMessage(String locale, String key) {
        Map<String, String> langMap = messages.get(locale.toLowerCase());
        if (langMap == null) langMap = messages.get(defaultLocale);

        String prefix = (langMap != null) ? langMap.getOrDefault("prefix", "") : "";
        return prefix + ((langMap != null) ? langMap.getOrDefault(key, key) : key);
    }

    // 가변 인자 처리 확인
    public void sendMessage(Player player, String key, Object... args) {
        String locale = player.getLocale();
        String msg = getMessage(locale, key);
        for (int i = 0; i < args.length; i++) {
            msg = msg.replace("{" + i + "}", String.valueOf(args[i]));
        }
        player.sendMessage(msg);
    }
}