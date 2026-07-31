package com.gmail.bobason01.petmanager.command;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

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
            plugin.getExpeditionManager().reload();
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

        if (sub.equals("revive")) {
            if (args.length < 2) {
                plugin.getLocaleManager().sendMessage(sender, "command-usage-revive");
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                plugin.getLocaleManager().sendMessage(sender, "command-player-not-found");
                return true;
            }

            List<PetData> pets = plugin.getPetStorageManager().getPets(target.getUniqueId());
            PetData revived = null;
            int count = 0;
            for (PetData pet : pets) {
                if (!pet.isDead()) continue;
                pet.setDeathTime(0);
                count++;
                if (revived == null) revived = pet;
            }

            if (count == 0) {
                plugin.getLocaleManager().sendMessage(sender, "command-pet-not-dead");
                return true;
            }

            plugin.getPetStorageManager().markDirty(target.getUniqueId());
            plugin.getPetStorageManager().saveUserData(target.getUniqueId());

            // Spawn one revived pet if none is out
            if (revived != null && plugin.getPetController().getPetEntity(target) == null) {
                plugin.getPetController().spawnPet(target, revived);
            }

            plugin.getLocaleManager().sendMessage(sender, "command-pet-revived", target.getName(), count);
            return true;
        }

        return false;
    }
}