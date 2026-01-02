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
            sender.sendMessage(plugin.getLocaleManager().getMessage("ko_kr", "command-player-only"));
            return true;
        }
        Player player = (Player) sender;

        if (args.length == 0) {
            new MainMenuGui(plugin).open(player);
            return true;
        }

        String sub = args[0].toLowerCase();
        PetData data = plugin.getPetController().getActivePetData(player);

        if (sub.equals("use") || sub.equals("skill") || sub.equals("cast")) {
            if (data == null || !data.isSpawned()) {
                plugin.getLocaleManager().sendMessage(player, "command-pet-not-spawned");
                return true;
            }
            if (args.length < 2) {
                plugin.getLocaleManager().sendMessage(player, "command-usage-use");
                return true;
            }

            plugin.getPetController().executePetCommand(player, args[1]);
            return true;
        }

        plugin.getLocaleManager().sendMessage(player, "command-unknown");
        plugin.getLocaleManager().sendMessage(player, "command-usage-pet");
        return true;
    }
}