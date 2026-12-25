package io.github.lumpq.darkforest.core.command;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthCommand;
import io.github.lumpq.darkforest.core.auth.EvaluationCommand;
import io.github.lumpq.darkforest.core.enchant.EnchantCommand;
import io.github.lumpq.darkforest.core.enhance.EnhanceCommand;
import io.github.lumpq.darkforest.core.family.FamilyCommand;
import io.github.lumpq.darkforest.core.game.ender.EndCommand;
import io.github.lumpq.darkforest.core.item.ItemCommand;
import io.github.lumpq.darkforest.core.pylon.PylonCommand;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.team.GameCommand;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import org.bukkit.command.CommandSender;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** {@code /darkforest}를 SnowLib 명령어로 등록합니다. 시작하지 못한 모듈의 하위 명령어는 빠집니다. */
public final class DarkforestCommand {
    private static final String ADMIN = "darkforest.admin";

    private final DarkforestImpl darkforest;
    private final Map<String, Runnable> reloads = new LinkedHashMap<>();

    public DarkforestCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        // 전체 다시 읽기는 이 순서로 실행. 설정 파일은 먼저 한 번만 읽음
        reloads.put("enhance", () -> {
            darkforest.enhanceEngine().reload();
            darkforest.enhance().reloadAll();
            darkforest.reloadStatTicker();
        });
        reloads.put("enchant", () -> {
            darkforest.enchantEngine().reload();
            darkforest.enchant().refreshActive();
        });
        // 아이템 정의와 비용은 강화와 인챈트가 함께 읽음
        reloads.put("item", () -> {
            reloads.get("enhance").run();
            reloads.get("enchant").run();
        });
        reloads.put("end", () -> {
            if (darkforest.endAccess() != null) darkforest.endAccess().reload();
            darkforest.startTasks();
        });
        reloads.put("auth", () -> { if (darkforest.auth() != null) darkforest.auth().reload(); });
        reloads.put("family", () -> {
            if (darkforest.familyService() == null) return;
            darkforest.familyService().load();
            darkforest.familyService().refreshOnlineNames();
            darkforest.familyService().syncDiscordChannels();
        });
        reloads.put("game", () -> { }); // 게임 설정은 사용할 때마다 읽으므로 파일만 다시 읽으면 됨
        reloads.put("pylon", darkforest::reloadPylonTask);
        reloads.put("world", darkforest::reloadWorldSettings);
        reloads.put("avatar", () -> { if (darkforest.avatarManager() != null) darkforest.avatarManager().reload(); });
        reloads.put("gamerule", () -> { if (darkforest.gameRules() != null) darkforest.gameRules().reload(); });
    }

    /** @param status 모듈별 시작 결과를 보여 주는 동작 */
    public void register(boolean enhanceReady, boolean enchantReady, Consumer<CommandSender> status) {
        SettingsCommand settings = new SettingsCommand(darkforest);
        Argument<String> target = Arguments.choice("대상", names()).optional(sender -> "all");
        Commands root = Commands.of("darkforest").aliases("df").description("Darkforest 관리")
                .sub("status", sub -> sub.description("모듈별 시작 결과").permission(ADMIN).executes(ctx -> status.accept(ctx.sender())))
                .sub("reload", sub -> sub.description("설정 다시 읽기").permission(ADMIN).argument(target)
                        .executes(ctx -> reload(ctx.sender(), ctx.get(target))))
                .sub("pack", sub -> sub.description("리소스팩 상태").permission(ADMIN).executes(ctx -> pack(ctx.sender()))
                        .sub("build", build -> build.description("리소스팩 다시 만들기").executes(ctx -> build(ctx.sender())))
                        .sub("send", send -> send.description("리소스팩 받기").playerOnly().executes(ctx ->
                                Reply.result(ctx.sender(), Snow.get().pack().send(ctx.player()), "리소스팩을 요청했습니다."))));
        if (enhanceReady) new ItemCommand(darkforest, settings).build(root);
        if (enhanceReady) new EnhanceCommand(darkforest, settings).build(root);
        if (enchantReady) new EnchantCommand(darkforest, settings).build(root);
        if (darkforest.endAccess() != null) new EndCommand(darkforest, settings).build(root);
        if (darkforest.auth() != null) {
            new AuthCommand(darkforest).build(root);
            new EvaluationCommand(darkforest).build(root);
        }
        if (darkforest.familyService() != null) new FamilyCommand(darkforest).build(root);
        if (darkforest.gameService() != null) new GameCommand(darkforest, settings).build(root);
        if (darkforest.pylonService() != null) new PylonCommand(darkforest, settings).build(root);
        SnowRegistry.registerCommand(darkforest.plugin(), root);
    }

    private String[] names() {
        String[] names = new String[reloads.size() + 1];
        names[0] = "all";
        System.arraycopy(reloads.keySet().toArray(String[]::new), 0, names, 1, reloads.size());
        return names;
    }

    private void reload(CommandSender sender, String target) {
        Scheduler.runGlobal(darkforest.plugin(), () -> {
            try {
                darkforest.reloadManagedConfig();
                reloads.forEach((name, action) -> { if (target.equals(name) || target.equals("all") && !name.equals("item")) action.run(); });
                Reply.ok(sender, "설정을 다시 불러왔습니다. (" + target + ")");
            } catch (RuntimeException e) {
                Reply.fail(sender, "설정 로드 실패: " + e.getMessage());
            }
        });
    }

    private void pack(CommandSender sender) {
        if (!darkforest.textures().enabled()) {
            Reply.info(sender, "리소스팩을 사용하지 않습니다. SnowLibrary config.yml 의 pack.enabled 와 Darkforest config.yml 의 textures.enabled 를 확인하세요.");
            return;
        }
        Reply.title(sender, "등록한 텍스처 " + darkforest.textures().count() + "개");
        Reply.info(sender, Snow.get().pack().last().isPresent() ? "SnowLibrary 서버 팩에 포함되어 있습니다." : "SnowLibrary가 아직 팩을 만들지 않았습니다.");
        Reply.info(sender, "직접 만든 텍스처는 plugins/Darkforest/pack 의 items, gui 폴더에 넣고 /darkforest pack build 를 실행하세요.");
    }

    private void build(CommandSender sender) {
        Snow.get().pack().build().whenComplete((result, error) -> Scheduler.runFor(darkforest.plugin(), sender, () -> {
            if (error != null) Reply.fail(sender, "리소스팩을 만들지 못했습니다: " + error.getMessage());
            else Reply.ok(sender, "리소스팩을 만들었습니다. 경고 " + result.warnings().size() + "건");
        }));
    }
}
