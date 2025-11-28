package com.gmail.bobason01.petmanager;

import com.gmail.bobason01.petmanager.command.PetAdminCommand;
import com.gmail.bobason01.petmanager.command.PetCommand;
import com.gmail.bobason01.petmanager.command.PetTabCompleter;
import com.gmail.bobason01.petmanager.gui.MainMenuGui;
import com.gmail.bobason01.petmanager.gui.PetEquipmentGui;
import com.gmail.bobason01.petmanager.gui.PetMenuGui;
import com.gmail.bobason01.petmanager.gui.PetStatGui;
import com.gmail.bobason01.petmanager.listener.PetCombatListener;
import com.gmail.bobason01.petmanager.listener.PetListener;
import com.gmail.bobason01.petmanager.listener.PetOwnerCreditListener;
import com.gmail.bobason01.petmanager.manager.ExpeditionManager;
import com.gmail.bobason01.petmanager.manager.LocaleManager;
import com.gmail.bobason01.petmanager.manager.PetController;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager;
import com.gmail.bobason01.petmanager.manager.PetStorageManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Logger;

public final class PetManager extends JavaPlugin {

    private static PetManager instance;
    private final Logger log = Logger.getLogger("PetManager");

    // Core Managers
    private LocaleManager localeManager;
    private PetDefinitionManager petDefinitionManager;
    private PetStorageManager petStorageManager;

    // Logic Managers
    private PetController petController;
    private ExpeditionManager expeditionManager;

    @Override
    public void onEnable() {
        instance = this;
        log.info("Initializing PetManager Ultimate...");

        // 1. Config & Resources
        saveDefaultConfig();

        // 2. Core Managers Initialization
        this.localeManager = new LocaleManager(this);
        this.petDefinitionManager = new PetDefinitionManager(this);
        this.petStorageManager = new PetStorageManager(this);

        // 3. Logic Managers Initialization
        this.petController = new PetController(this);
        this.expeditionManager = new ExpeditionManager(this);

        // 4. Command Registration
        if (getCommand("pet") != null) {
            getCommand("pet").setExecutor(new PetCommand(this));
            getCommand("pet").setTabCompleter(new PetTabCompleter(this));
        }
        if (getCommand("petadmin") != null) {
            getCommand("petadmin").setExecutor(new PetAdminCommand(this));
            getCommand("petadmin").setTabCompleter(new PetTabCompleter(this));
        }

        // 5. Listener & GUI Registration
        getServer().getPluginManager().registerEvents(new PetListener(this), this);
        getServer().getPluginManager().registerEvents(new PetCombatListener(this), this);
        getServer().getPluginManager().registerEvents(new PetOwnerCreditListener(this), this);
        getServer().getPluginManager().registerEvents(new MainMenuGui(this), this);
        getServer().getPluginManager().registerEvents(new PetEquipmentGui(this), this);
        getServer().getPluginManager().registerEvents(new PetMenuGui(this), this);
        getServer().getPluginManager().registerEvents(new PetStatGui(this), this);

        log.info("PetManager has been enabled successfully! (MythicMobs Mode)");
    }

    // [핵심] 플러그인 비활성화 시 호출되는 메서드
    @Override
    public void onDisable() {
        // [오류 해결] 새로운 태스크 등록 없이, 펫 제거 로직을 동기적으로 실행합니다.
        if (petController != null) {
            petController.despawnAllPets();
        }
        if (petStorageManager != null) {
            petStorageManager.saveAllData();
        }
        log.info("PetManager has been disabled.");
    }

    public static PetManager getInstance() {
        return instance;
    }

    // Getters for Managers
    public LocaleManager getLocaleManager() { return localeManager; }
    public PetDefinitionManager getPetDefinitionManager() { return petDefinitionManager; }
    public PetStorageManager getPetStorageManager() { return petStorageManager; }
    public PetController getPetController() { return petController; }
    public ExpeditionManager getExpeditionManager() { return expeditionManager; }
}