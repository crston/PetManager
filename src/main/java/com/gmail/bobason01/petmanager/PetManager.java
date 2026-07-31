package com.gmail.bobason01.petmanager;

import com.gmail.bobason01.petmanager.command.PetAdminCommand;
import com.gmail.bobason01.petmanager.command.PetCommand;
import com.gmail.bobason01.petmanager.command.PetTabCompleter;
import com.gmail.bobason01.petmanager.gui.*;
import com.gmail.bobason01.petmanager.listener.PetCombatListener;
import com.gmail.bobason01.petmanager.listener.PetListener;
import com.gmail.bobason01.petmanager.listener.PetOwnerCreditListener;
import com.gmail.bobason01.petmanager.manager.*;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.logging.Logger;

public final class PetManager extends JavaPlugin {

    private static PetManager instance;
    private final Logger log = Logger.getLogger("PetManager");

    private LocaleManager localeManager;
    private PetDefinitionManager petDefinitionManager;
    private PetStorageManager petStorageManager;
    private PetController petController;
    private ExpeditionManager expeditionManager;

    @Override
    public void onEnable() {
        instance = this;
        log.info("Initializing PetManager Ultimate...");

        // 1. 설정 저장 및 기본 데이터 폴더/파일 초기화
        saveDefaultConfig();
        setupDefaultPetFiles();

        // 2. 매니저 초기화
        this.localeManager = new LocaleManager(this);
        this.petDefinitionManager = new PetDefinitionManager(this);
        com.gmail.bobason01.petmanager.utils.PetStatHelper.reload(this);
        this.petStorageManager = new PetStorageManager(this);
        this.petController = new PetController(this);
        this.expeditionManager = new ExpeditionManager(this);

        // 3. 명령어 등록
        if (getCommand("pet") != null) {
            getCommand("pet").setExecutor(new PetCommand(this));
            getCommand("pet").setTabCompleter(new PetTabCompleter(this));
        }
        if (getCommand("petadmin") != null) {
            getCommand("petadmin").setExecutor(new PetAdminCommand(this));
            getCommand("petadmin").setTabCompleter(new PetTabCompleter(this));
        }

        // 4. 이벤트 리스너 등록
        getServer().getPluginManager().registerEvents(new PetListener(this), this);
        getServer().getPluginManager().registerEvents(new PetCombatListener(this), this);
        getServer().getPluginManager().registerEvents(new PetOwnerCreditListener(this), this);

        // 5. GUI 리스너 등록 (가방 GUI 포함)
        MainMenuGui mainMenuGui = new MainMenuGui(this);
        getServer().getPluginManager().registerEvents(mainMenuGui, this);
        getServer().getPluginManager().registerEvents(new MainMenuLiveUpdater(this, mainMenuGui), this);
        getServer().getPluginManager().registerEvents(new PetMenuGui(this), this);
        getServer().getPluginManager().registerEvents(new PetStatGui(this), this);
        getServer().getPluginManager().registerEvents(new PetEquipmentGui(this), this);
        getServer().getPluginManager().registerEvents(new PetInventoryGui(this), this);
        getServer().getPluginManager().registerEvents(new ExpeditionGui(this), this);

        log.info("PetManager has been enabled successfully!");
    }

    /**
     * [Added] pets 폴더를 생성하고 기본 예제 파일을 복사합니다.
     * 폴더가 비어있을 때만 example.yml을 생성합니다.
     */
    private void setupDefaultPetFiles() {
        File petsFolder = new File(getDataFolder(), "pets");

        // 1. pets 폴더가 없으면 생성
        if (!petsFolder.exists()) {
            if (petsFolder.mkdirs()) {
                log.info("Created 'pets' folder.");
            }
        }

        // 2. 폴더 내 파일 리스트 확인
        File[] files = petsFolder.listFiles();

        // 3. 파일이 하나도 없는 경우에만 example.yml 복사
        if (files == null || files.length == 0) {
            log.info("No pet files found. Generating example.yml...");
            // resources 폴더 내의 pets/example.yml을 복사하여 저장합니다.
            // false로 설정하여 이미 파일이 있다면 덮어쓰지 않도록 합니다.
            saveResource("pets/example.yml", false);
        }
    }

    @Override
    public void onDisable() {
        // 서버 종료 시 펫 정리
        if (petController != null) {
            petController.despawnAllPets();
        }
        // 데이터 저장
        if (petStorageManager != null) {
            petStorageManager.shutdown();
        }
        log.info("PetManager has been disabled.");
    }

    public static PetManager getInstance() { return instance; }

    // Getters
    public LocaleManager getLocaleManager() { return localeManager; }
    public PetDefinitionManager getPetDefinitionManager() { return petDefinitionManager; }
    public PetStorageManager getPetStorageManager() { return petStorageManager; }
    public PetController getPetController() { return petController; }
    public ExpeditionManager getExpeditionManager() { return expeditionManager; }
}