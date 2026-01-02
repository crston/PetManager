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
            plugin.getLocaleManager().sendMessage(sender, "command-no-permission");
            return true;
        }

        if (args.length == 0) {
            plugin.getLocaleManager().sendMessage(sender, "command-usage-admin");
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("reload")) {
            plugin.reloadConfig();
            plugin.getLocaleManager().loadLocales();
            plugin.getPetDefinitionManager().loadConfig();
            plugin.getLocaleManager().sendMessage(sender, "command-reload");
            return true;
        }

        if (sub.equals("create")) {
            if (args.length < 4) {
                plugin.getLocaleManager().sendMessage(sender, "command-usage-create");
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                plugin.getLocaleManager().sendMessage(sender, "command-player-not-found");
                return true;
            }

            String petId = args[2];
            if (plugin.getPetDefinitionManager().getDefinition(petId) == null) {
                plugin.getLocaleManager().sendMessage(sender, "command-invalid-pet-id");
                return true;
            }

            String name = args[3].replace("_", " ");
            plugin.getPetStorageManager().addPet(target.getUniqueId(), petId, name);
            plugin.getLocaleManager().sendMessage(sender, "command-pet-created", target.getName(), name);
            return true;
        }

        if (sub.equals("giveexp")) {
            if (args.length < 3) return false;
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) return false;

            PetData activePet = plugin.getPetController().getActivePetData(target);
            if (activePet == null) {
                plugin.getLocaleManager().sendMessage(sender, "command-no-active-pet");
                return true;
            }

            double amt = Double.parseDouble(args[2]);
            plugin.getPetController().addExp(target, activePet, amt);
            plugin.getLocaleManager().sendMessage(sender, "command-exp-given", amt);
            return true;
        }

        return false;
    }
}