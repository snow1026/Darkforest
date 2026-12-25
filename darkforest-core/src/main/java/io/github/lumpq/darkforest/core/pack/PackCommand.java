package io.github.lumpq.darkforest.core.pack;

import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.pack.GlyphRegistry.Glyph;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /darkforest pack ...   (DarkforestCommand 가 연결, args 는 "pack" 뒤부터)
 *   build            pack/ 폴더를 변환해 리소스팩 zip 을 다시 만든다
 *   info             팩 상태 (파일 수, 글리프 수, zip 경로/크기/sha1, 배포 주소)
 *   glyphs           등록된 글리프 목록 (코드포인트)
 *   sample           예제 이미지(ui/enhance/classic.png, item/enhance/enhance_stone.png, icon/enhance/star.png) 생성
 *   send [플레이어]   리소스팩을 보낸다
 */
public final class PackCommand {
    private static final List<String> SUBS = List.of("build", "info", "glyphs", "sample", "send", "settings");

    private final Pack pack;
    private final SettingsCommand settings;

    public PackCommand(Pack pack, SettingsCommand settings) {
        this.pack = pack;
        this.settings = settings;
    }

    public void handle(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("darkforest.admin")) {
            msg(sender, "권한이 없습니다.", NamedTextColor.RED);
            return;
        }
        // 팩이 꺼져 있어도 다시 켤 수 있도록 enabled 검사보다 먼저 처리
        if (args.length > 0 && args[0].equalsIgnoreCase("settings")) {
            settings.handle(sender, "pack", Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (!pack.enabled()) {
            msg(sender, "리소스팩 기능이 꺼져 있습니다. (pack.yml enabled: false)", NamedTextColor.RED);
            return;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "build" -> {
                msg(sender, "리소스팩 빌드를 시작했습니다.", NamedTextColor.YELLOW);
                pack.buildAsync().whenComplete((result, error) -> Scheduler.runFor(pack.plugin(), sender, () -> {
                    if (error != null || result == null) {
                        msg(sender, "빌드에 실패했습니다. 콘솔을 확인하세요.", NamedTextColor.RED);
                    } else {
                        msg(sender, "빌드 완료: 파일 " + result.files() + "개, 글리프 " + result.glyphs() + "개, "
                                + result.bytes() + " bytes, " + result.millis() + "ms", NamedTextColor.GREEN);
                        if (!result.warnings().isEmpty()) msg(sender, "경고 " + result.warnings().size() + "건 (콘솔 참고)", NamedTextColor.YELLOW);
                    }
                }));
            }
            case "info" -> info(sender, label);
            case "glyphs" -> {
                if (pack.glyphs().isEmpty()) msg(sender, "등록된 글리프가 없습니다.", NamedTextColor.GRAY);
                for (Glyph g : pack.glyphs()) {
                    msg(sender, String.format("U+%04X  %s  (폭 %d, 높이 %d, ascent %d)", g.codepoint(), g.key(),
                            g.advance(), g.height(), g.ascent()), NamedTextColor.GRAY);
                }
            }
            case "sample" -> {
                try {
                    List<String> created = SampleAssets.create(pack.dir());
                    msg(sender, created.isEmpty() ? "이미 예제 파일이 모두 있습니다."
                            : "예제 생성: " + String.join(", ", created) + "  ->  /" + label + " pack build", NamedTextColor.GREEN);
                } catch (IOException e) {
                    msg(sender, "예제를 만들지 못했습니다: " + e.getMessage(), NamedTextColor.RED);
                }
            }
            case "send" -> {
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1])
                        : sender instanceof Player p ? p : null;
                if (target == null) {
                    msg(sender, "대상 플레이어를 찾을 수 없습니다.", NamedTextColor.RED);
                } else if (pack.send(target)) {
                    msg(sender, target.getName() + " 에게 리소스팩을 보냈습니다.", NamedTextColor.GREEN);
                } else {
                    msg(sender, "보낼 수 없습니다. 팩이 빌드되었는지, send.url 또는 host 설정이 있는지 확인하세요.", NamedTextColor.RED);
                }
            }
            default -> msg(sender, "사용법: /" + label + " pack <" + String.join("|", SUBS) + ">", NamedTextColor.GRAY);
        }
    }

    private void info(CommandSender sender, String label) {
        PackConfig c = pack.config();
        msg(sender, "네임스페이스 " + c.namespace + " · 글꼴 " + c.namespace + ":" + c.font
                + " · 폴더 " + String.join(", ", c.types.keySet()), NamedTextColor.YELLOW);
        PackBuilder.Result r = pack.lastBuild();
        if (r == null) {
            msg(sender, "아직 빌드된 팩이 없습니다. /" + label + " pack build", NamedTextColor.GRAY);
        } else {
            msg(sender, "zip: " + r.zip() + " (" + r.bytes() + " bytes)", NamedTextColor.GRAY);
            msg(sender, "sha1: " + r.sha1() + " · 글리프 " + r.glyphs() + "개", NamedTextColor.GRAY);
        }
        String url = c.send.enabled() || c.host.enabled() ? pack.url() : "(배포 안 함)";
        msg(sender, "전송 " + (c.send.enabled() ? "ON" : "OFF") + " · 호스팅 " + (c.host.enabled() ? "ON" : "OFF")
                + " · 주소 " + url, NamedTextColor.GRAY);
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("settings")) {
            return settings.complete(sender, "pack", Arrays.copyOfRange(args, 1, args.length));
        }
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("send")) {
            for (String playerName : Scheduler.onlinePlayerNames()) {
                if (playerName.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(playerName);
            }
        }
        return out;
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        TextUtil.send(sender, Component.text(text, color));
    }
}
