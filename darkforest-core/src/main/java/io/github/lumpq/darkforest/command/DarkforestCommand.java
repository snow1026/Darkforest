package io.github.lumpq.darkforest.command;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.auth.AuthCommand;
import io.github.lumpq.darkforest.auth.EvaluationCommand;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.EnchantCommand;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.enhance.api.EnhanceApiEngine;
import io.github.lumpq.darkforest.enhance.Enhance;
import io.github.lumpq.darkforest.enhance.EnhanceCommand;
import io.github.lumpq.darkforest.family.FamilyCommand;
import io.github.lumpq.darkforest.game.ender.EndCommand;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.pack.PackCommand;
import io.github.lumpq.darkforest.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /darkforest 의 최상위 명령어. 종류별 명령어를 나눠 맡깁니다.
 *   reload [all|enhance|enchant|pack|end|auth|family|avatar|gamerule] 설정 다시 읽기 (기본 all)
 *   enhance ...                   -> EnhanceCommand (open, give, refresh, setlevel, info)
 *   enchant ...                   -> EnchantCommand (open, info, roll, lock, unlock, ...)
 *   pack ...                      -> PackCommand  (build, info, glyphs, sample, send)
 *   end ...                       -> EndCommand   (status, reopen)
 *   auth ...                      -> AuthCommand  (register, delete, block, unblock, stop, start, list, info)
 *   family ...                    -> FamilyCommand (가문 관리)
 *   evaluation start              -> Discord 유저 평가 시작
 */
public final class DarkforestCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("reload", "enhance", "enchant", "pack", "end", "auth", "family", "evaluation");
    private static final List<String> RELOAD_TARGETS = List.of("all", "enhance", "enchant", "pack", "end", "auth", "family", "world", "avatar", "gamerule");

    private final Darkforest plugin;
    private final EnhanceCommand enhance;
    private final EnchantCommand enchant;
    private final PackCommand pack;
    private final EndCommand end;
    private final AuthCommand auth;
    private final FamilyCommand family;
    private final EvaluationCommand evaluation;

    public DarkforestCommand(Darkforest plugin, EnhanceCommand enhance, EnchantCommand enchant,
                            PackCommand pack, EndCommand end, AuthCommand auth, FamilyCommand family) {
        this.plugin = plugin;
        this.enhance = enhance;
        this.enchant = enchant;
        this.pack = pack;
        this.end = end;
        this.auth = auth;
        this.family = family;
        this.evaluation = new EvaluationCommand(plugin);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String @NotNull [] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        String[] rest = args.length > 0 ? Arrays.copyOfRange(args, 1, args.length) : args;

        switch (sub) {
            case "reload" -> reload(sender, label, rest);
            case "enhance" -> enhance.handle(sender, label, rest);
            case "enchant" -> enchant.handle(sender, label, rest);
            case "pack" -> pack.handle(sender, label, rest);
            case "end" -> end.handle(sender, label, rest);
            case "auth" -> auth.handle(sender, label + " auth", rest);
            case "family" -> family.handle(sender, label + " family", rest);
            case "evaluation" -> evaluation.handle(sender, label, rest);
            default -> TextUtil.send(sender, Component.text(
                    "사용법: /" + label + " <" + String.join("|", SUBS) + ">", NamedTextColor.GRAY));
        }
        return true;
    }

    private void reload(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("darkforest.admin")) {
            TextUtil.send(sender, Component.text("권한이 없습니다.", NamedTextColor.RED));
            return;
        }
        String target = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "all";
        if (!RELOAD_TARGETS.contains(target)) {
            TextUtil.send(sender, Component.text("사용법: /" + label + " reload [" + String.join("|", RELOAD_TARGETS) + "]",
                    NamedTextColor.GRAY));
            return;
        }
        boolean all = target.equals("all");
        try {
            // enhance 의 커스텀 아이템이 팩의 아이템 모델을 쓰므로 팩을 가장 먼저
            if (all || target.equals("pack")) {
                Pack.reload(false);
            }
            if (all || target.equals("enhance") || target.equals("enchant") || target.equals("end") || target.equals("auth") || target.equals("family") || target.equals("world") || target.equals("avatar") || target.equals("gamerule")) {
                plugin.reloadManagedConfig(); // config.yml (기본 키 병합 포함)
            }
            if (all || target.equals("enhance")) {
                Enhance.reload();
                EnhanceApiEngine.reloadAll();
                plugin.reloadStatTicker();
            }
            if (all || target.equals("enchant")) {
                EnchantApiEngine.refreshActive();
                Enchant.reload();        // enchant/enchant.yml
            }
            if (all || target.equals("end")) {
                plugin.access.reload();
                plugin.startTasks();
            }
            if (all || target.equals("auth")) {
                plugin.auth.reload();    // 등록 파일 다시 읽기 + 디스코드 봇 재시작
            }
            if (all || target.equals("family")) {
                plugin.families.load();
                plugin.families.refreshOnlineNames();
                plugin.families.syncDiscordChannels();
            }
            if (all || target.equals("world") || target.equals("family")) {
                plugin.reloadWorldSettings();
            }
            if (all || target.equals("avatar")) {
                plugin.avatars.reload(); // 아바타 설정 적용 후 다시 소환
            }
            if (all || target.equals("gamerule")) {
                plugin.gameRules.reload(); // 게임룰 다시 적용
            }
            TextUtil.send(sender, Component.text("설정을 다시 불러왔습니다. (" + target + ")", NamedTextColor.GREEN));
        } catch (Exception e) {
            TextUtil.send(sender, Component.text("설정 로드 실패: " + e.getMessage(), NamedTextColor.RED));
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String alias, @NotNull String @NotNull [] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 0) return out;
        String first = args[0].toLowerCase(Locale.ROOT);

        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(first)) out.add(s);
            return out;
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (first) {
            case "enhance" -> out.addAll(enhance.complete(sender, rest));
            case "enchant" -> out.addAll(enchant.complete(sender, rest));
            case "pack" -> out.addAll(pack.complete(sender, rest));
            case "end" -> out.addAll(end.complete(sender, rest));
            case "auth" -> out.addAll(auth.complete(sender, rest));
            case "family" -> out.addAll(family.complete(sender, rest));
            case "evaluation" -> out.addAll(evaluation.complete(sender, rest));
            case "reload" -> {
                if (args.length == 2) {
                    for (String s : RELOAD_TARGETS) if (s.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(s);
                }
            }
            default -> { }
        }
        return out;
    }
}
