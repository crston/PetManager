package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class LocaleManager {

    private final PetManager plugin;
    private final Map<String, YamlConfiguration> loadedLocales = new HashMap<>();
    private final String defaultLocale;

    public LocaleManager(PetManager plugin) {
        this.plugin = plugin;
        this.defaultLocale = plugin.getConfig().getString("system.default-locale", "en_us").toLowerCase();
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

    public void loadLocales() {
        loadedLocales.clear();
        File langFolder = new File(plugin.getDataFolder(), "lang");
        File[] files = langFolder.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.getName().startsWith("lang_") && file.getName().endsWith(".yml")) {
                String langCode = file.getName().replace("lang_", "").replace(".yml", "").toLowerCase();
                YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
                loadedLocales.put(langCode, config);
            }
        }
        plugin.getLogger().info("Loaded " + loadedLocales.size() + " locales.");
    }

    public String getMessage(String locale, String key) {
        YamlConfiguration config = loadedLocales.get(locale.toLowerCase());
        if (config == null) config = loadedLocales.get(defaultLocale);

        String prefix = (config != null) ? config.getString("prefix", "") : "";
        String msg = (config != null) ? config.getString(key, key) : key;

        return ChatColor.translateAlternateColorCodes('&', prefix + msg);
    }

    public List<String> getMessageList(String locale, String key) {
        YamlConfiguration config = loadedLocales.get(locale.toLowerCase());
        if (config == null) config = loadedLocales.get(defaultLocale);

        if (config != null && config.isList(key)) {
            return config.getStringList(key).stream()
                    .map(s -> ChatColor.translateAlternateColorCodes('&', s))
                    .collect(Collectors.toList());
        }
        return new ArrayList<>();
    }

    public void sendMessage(Player player, String key, Object... args) {
        sendMessage(player, player.getLocale(), key, args);
    }

    public void sendMessage(org.bukkit.command.CommandSender sender, String key, Object... args) {
        String locale = (sender instanceof Player) ? ((Player) sender).getLocale() : defaultLocale;
        sendMessage(sender, locale, key, args);
    }

    private void sendMessage(org.bukkit.command.CommandSender sender, String locale, String key, Object... args) {
        String msg = getMessage(locale, key);
        for (int i = 0; i < args.length; i++) {
            msg = msg.replace("{" + i + "}", String.valueOf(args[i]));
        }
        sender.sendMessage(msg);
    }
}