package com.gmail.bobason01.petmanager.command;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PetTabCompleter implements TabCompleter {

    private final PetManager plugin;

    public PetTabCompleter(PetManager plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();

        if (command.getName().equalsIgnoreCase("petadmin")) {
            if (args.length == 1) {
                suggestions.addAll(Arrays.asList("create", "giveexp", "setlevel", "revive", "reload"));
                StringUtil.copyPartialMatches(args[0], suggestions, completions);
            } else if (args.length == 2) {
                if (!args[0].equalsIgnoreCase("reload")) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        suggestions.add(p.getName());
                    }
                    StringUtil.copyPartialMatches(args[1], suggestions, completions);
                }
            } else if (args.length == 3) {
                if (args[0].equalsIgnoreCase("create")) {
                    for (PetDefinition def : plugin.getPetDefinitionManager().getAllDefinitions()) {
                        suggestions.add(def.id);
                    }
                    StringUtil.copyPartialMatches(args[2], suggestions, completions);
                } else if (args[0].equalsIgnoreCase("giveexp") || args[0].equalsIgnoreCase("setlevel")) {
                    suggestions.addAll(Arrays.asList("10", "100", "1000"));
                    StringUtil.copyPartialMatches(args[2], suggestions, completions);
                }
            }
        }

        Collections.sort(completions);
        return completions;
    }
}