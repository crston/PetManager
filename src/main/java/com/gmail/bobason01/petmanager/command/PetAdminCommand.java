package com.gmail.bobason01.petmanager.command;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PetAdminCommand implements CommandExecutor {
    private final PetManager plugin;
    public PetAdminCommand(PetManager plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("petmanager.admin")) {
            sender.sendMessage(plugin.getLocaleManager().getMessage("ko_kr", "command-no-permission"));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§cUsage: /petadmin <create|giveexp|setlevel|reload>");
            return true;
        }

        String sub = args[0].toLowerCase();

        // 1. Reload
        if (sub.equals("reload")) {
            plugin.reloadConfig();
            plugin.getLocaleManager().loadLocales();
            plugin.getPetDefinitionManager().loadConfig();
            sender.sendMessage("§aConfiguration reloaded.");
            return true;
        }

        // 2. Create Pet: /petadmin create <player> <petId> <name>
        if (sub.equals("create")) {
            if (args.length < 4) {
                sender.sendMessage("§cUsage: /petadmin create <player> <petId> <name>");
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) { sender.sendMessage("§cPlayer not found."); return true; }

            String petId = args[2];
            if (plugin.getPetDefinitionManager().getDefinition(petId) == null) {
                sender.sendMessage("§cInvalid Pet ID.");
                return true;
            }

            String name = args[3].replace("_", " "); // 언더바를 공백으로 치환
            plugin.getPetStorageManager().addPet(target.getUniqueId(), petId, name);
            sender.sendMessage("§aCreated pet '" + name + "' for " + target.getName());
            return true;
        }

        // 3. Give Exp: /petadmin giveexp <player> <amount>
        if (sub.equals("giveexp")) {
            if (args.length < 3) return false;
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) return false;

            PetData activePet = plugin.getPetController().getActivePetData(target);
            if (activePet == null) {
                sender.sendMessage("§cTarget has no active pet.");
                return true;
            }

            double amt = Double.parseDouble(args[2]);
            plugin.getPetController().addExp(target, activePet, amt);
            sender.sendMessage("§aGave " + amt + " EXP.");
            return true;
        }

        return false;
    }
}