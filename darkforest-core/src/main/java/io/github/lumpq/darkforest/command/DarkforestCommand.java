package io.github.lumpq.darkforest.command;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.auth.AuthCommand;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.EnchantCommand;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceCommand;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.game.ender.EndCommand;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.pack.PackCommand;
import io.github.lumpq.darkforest.platform.PlatformText;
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
 *   reload [all|force|enchant|pack|end|auth|avatar|gamerule] 설정 다시 읽기 (기본 all)
 *   force ...                     -> ForceCommand (open, give, refresh, setlevel, info)
 *   enchant ...                   -> EnchantCommand (open, info, roll, lock, unlock, ...)
 *   pack ...                      -> PackCommand  (build, info, glyphs, sample, send)
 *   end ...                       -> EndCommand   (status, reopen)
 *   auth ...                      -> AuthCommand  (register, delete, block, unblock, stop, start, list, info)
 */
public final class DarkforestCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("reload", "force", "enchant", "pack", "end", "auth");
    private static final List<String> RELOAD_TARGETS =
            List.of("all", "force", "enchant", "pack", "end", "auth", "avatar", "gamerule");

    private final Darkforest plugin;
    private final ForceCommand force;
    private final EnchantCommand enchant;
    private final PackCommand pack;
    private final EndCommand end;
    private final AuthCommand auth;

    public DarkforestCommand(Darkforest plugin, ForceCommand force, EnchantCommand enchant,
                            PackCommand pack, EndCommand end, AuthCommand auth) {
        this.plugin = plugin;
        this.force = force;
        this.enchant = enchant;
        this.pack = pack;
        this.end = end;
        this.auth = auth;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label,
                             @NotNull String @NotNull [] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        String[] rest = args.length > 0 ? Arrays.copyOfRange(args, 1, args.length) : args;

        switch (sub) {
            case "reload" -> reload(sender, label, rest);
            case "force" -> force.handle(sender, label, rest);
            case "enchant" -> enchant.handle(sender, label, rest);
            case "pack" -> pack.handle(sender, label, rest);
            case "end" -> end.handle(sender, label, rest);
            case "auth" -> auth.handle(sender, label + " auth", rest);
            default -> PlatformText.send(sender, Component.text(
                    "사용법: /" + label + " <" + String.join("|", SUBS) + ">", NamedTextColor.GRAY));
        }
        return true;
    }

    private void reload(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("darkforest.admin")) {
            PlatformText.send(sender, Component.text("권한이 없습니다.", NamedTextColor.RED));
            return;
        }
        String target = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "all";
        if (!RELOAD_TARGETS.contains(target)) {
            PlatformText.send(sender, Component.text("사용법: /" + label + " reload [" + String.join("|", RELOAD_TARGETS) + "]",
                    NamedTextColor.GRAY));
            return;
        }
        boolean all = target.equals("all");
        try {
            // force 의 커스텀 아이템이 팩의 아이템 모델을 쓰므로 팩을 가장 먼저
            if (all || target.equals("pack")) {
                Pack.reload(false);
            }
            if (all || target.equals("force") || target.equals("enchant") || target.equals("end") || target.equals("auth") || target.equals("avatar") || target.equals("gamerule")) {
                plugin.reloadConfig();   // config.yml (registry, enchant, 엔드/네더 설정, auth, avatar, gamerules)
            }
            if (all || target.equals("force")) {
                Force.reload();          // force/force.yml, force/items.yml
                ForceApiEngine.reloadAll();    // force/attributes/*, force/skills/*, costs.yml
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
            if (all || target.equals("avatar")) {
                plugin.avatars.reload(); // 아바타 설정 적용 후 다시 소환
            }
            if (all || target.equals("gamerule")) {
                plugin.gameRules.reload(); // 게임룰 다시 적용
            }
            PlatformText.send(sender, Component.text("설정을 다시 불러왔습니다. (" + target + ")", NamedTextColor.GREEN));
        } catch (Exception e) {
            PlatformText.send(sender, Component.text("설정 로드 실패: " + e.getMessage(), NamedTextColor.RED));
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String alias, @NotNull String @NotNull [] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 0) return out;
        String first = args[0].toLowerCase(Locale.ROOT);

        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(first)) out.add(s);
            return out;
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        switch (first) {
            case "force" -> out.addAll(force.complete(sender, rest));
            case "enchant" -> out.addAll(enchant.complete(sender, rest));
            case "pack" -> out.addAll(pack.complete(sender, rest));
            case "end" -> out.addAll(end.complete(sender, rest));
            case "auth" -> out.addAll(auth.complete(sender, rest));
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
