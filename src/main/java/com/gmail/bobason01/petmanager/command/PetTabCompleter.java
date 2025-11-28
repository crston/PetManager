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

        // 명령어: /petadmin <subcommand>
        if (command.getName().equalsIgnoreCase("petadmin")) {

            // 1번째 인자: 명령어 목록 (create, giveexp, setlevel, reload)
            if (args.length == 1) {
                suggestions.addAll(Arrays.asList("create", "giveexp", "setlevel", "reload"));
                StringUtil.copyPartialMatches(args[0], suggestions, completions);
            }

            // 2번째 인자: 플레이어 이름 (reload 제외)
            else if (args.length == 2) {
                if (!args[0].equalsIgnoreCase("reload")) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        suggestions.add(p.getName());
                    }
                    StringUtil.copyPartialMatches(args[1], suggestions, completions);
                }
            }

            // 3번째 인자: 세부 설정
            else if (args.length == 3) {
                // create 명령어인 경우 -> 펫 ID 목록 추천
                if (args[0].equalsIgnoreCase("create")) {
                    // [핵심] PetDefinitionManager에서 모든 펫 ID 가져오기
                    for (PetDefinition def : plugin.getPetDefinitionManager().getAllDefinitions()) {
                        suggestions.add(def.id);
                    }
                    StringUtil.copyPartialMatches(args[2], suggestions, completions);
                }
                // 경험치/레벨 명령어인 경우 -> 숫자 추천
                else if (args[0].equalsIgnoreCase("giveexp") || args[0].equalsIgnoreCase("setlevel")) {
                    suggestions.addAll(Arrays.asList("10", "100", "1000"));
                    StringUtil.copyPartialMatches(args[2], suggestions, completions);
                }
            }
        }

        Collections.sort(completions);
        return completions;
    }
}