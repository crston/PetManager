package com.gmail.bobason01.petmanager.command;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.gui.MainMenuGui;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PetCommand implements CommandExecutor {
    private final PetManager plugin;

    public PetCommand(PetManager plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Player only.");
            return true;
        }
        Player player = (Player) sender;

        // 1. 인자가 없으면 메인 GUI 오픈 (/pet)
        if (args.length == 0) {
            new MainMenuGui(plugin).open(player);
            return true;
        }

        String sub = args[0].toLowerCase();
        PetData data = plugin.getPetController().getActivePetData(player);

        // 2. /pet use <alias> (수동 명령 실행)
        if (sub.equals("use") || sub.equals("skill") || sub.equals("cast")) {
            if (data == null || !data.isSpawned()) {
                player.sendMessage("§c펫이 소환되어 있지 않습니다.");
                return true;
            }
            if (args.length < 2) {
                player.sendMessage("§c사용법: /pet use <명령어이름>");
                return true;
            }

            // 커스텀 명령 실행 로직을 Controller에게 위임
            plugin.getPetController().executePetCommand(player, args[1]);
            return true;
        }

        // 3. 기타 명령어 처리
        player.sendMessage("§c알 수 없는 명령어입니다. 사용법: /pet (메뉴) 또는 /pet use <alias>");
        return true;
    }
}