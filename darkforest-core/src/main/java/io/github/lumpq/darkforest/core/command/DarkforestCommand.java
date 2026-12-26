package io.github.lumpq.darkforest.core.command;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.admin.AdminMenu;
import io.github.lumpq.darkforest.core.auth.AuthCommand;
import io.github.lumpq.darkforest.core.auth.EvaluationCommand;
import io.github.lumpq.darkforest.core.backup.BackupCommand;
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

import java.util.function.Consumer;

/** {@code /darkforest}를 SnowLib 명령어로 등록합니다. 시작하지 못한 모듈의 하위 명령어는 빠집니다. */
public final class DarkforestCommand {
    private final DarkforestImpl darkforest;
    private final Reloads reloads;

    public DarkforestCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.reloads = new Reloads(darkforest);
    }

    /** @param status 모듈별 시작 결과를 보여 주는 동작 */
    public void register(boolean enhanceReady, boolean enchantReady, Consumer<CommandSender> status) {
        SettingsCommand settings = new SettingsCommand(darkforest);
        Argument<String> target = Arguments.choice("대상", names()).optional(sender -> "all");
        Commands root = Commands.of("darkforest").aliases("df").description("Darkforest 관리")
                .sub("status", sub -> sub.description("모듈별 시작 결과").permission(Access.VIEW).executes(ctx -> status.accept(ctx.sender())))
                .sub("reload", sub -> sub.description("설정 다시 읽기").permission(Access.SETTINGS).argument(target)
                        .executes(ctx -> reload(ctx.sender(), ctx.get(target))))
                .sub("pack", sub -> sub.description("리소스팩 상태").permission(Access.SETTINGS).executes(ctx -> pack(ctx.sender()))
                        .sub("build", build -> build.description("리소스팩 다시 만들기").executes(ctx -> build(ctx.sender())))
                        .sub("send", send -> send.description("리소스팩 받기").playerOnly().executes(ctx ->
                                Reply.result(ctx.sender(), Snow.get().pack().send(ctx.player()), "리소스팩을 요청했습니다."))));
        if (enhanceReady) new ItemCommand(darkforest, settings).build(root);
        if (darkforest.runeService() != null) new io.github.lumpq.darkforest.core.rune.RuneCommand(darkforest).build(root);
        if (enhanceReady) new EnhanceCommand(darkforest, settings).build(root);
        if (enchantReady) new EnchantCommand(darkforest, settings).build(root);
        if (darkforest.endAccess() != null) new EndCommand(darkforest, settings).build(root);
        if (darkforest.auth() != null) {
            new AuthCommand(darkforest).build(root);
            new EvaluationCommand(darkforest).build(root);
        }
        if (darkforest.familyService() != null) new FamilyCommand(darkforest).build(root);
        if (darkforest.votes() != null) new io.github.lumpq.darkforest.core.council.VoteCommand(darkforest).build(root);
        if (darkforest.gameService() != null) new GameCommand(darkforest, settings).build(root);
        if (darkforest.pylonService() != null) new PylonCommand(darkforest, settings).build(root);
        if (darkforest.backups() != null) new BackupCommand(darkforest).build(root);
        new io.github.lumpq.darkforest.core.rules.RuleCommand(darkforest).build(root);
        new io.github.lumpq.darkforest.core.admin.AdminCommands(darkforest).build(root);
        AdminMenu admin = new AdminMenu(darkforest, reloads, settings);
        root.sub("admin", sub -> sub.aliases("관리자").description("관리자 화면 열기").permission(Access.VIEW).playerOnly().executes(ctx -> admin.open(ctx.player())));
        SnowRegistry.registerCommand(darkforest.plugin(), root);
    }

    private String[] names() {
        String[] names = new String[reloads.names().size() + 1];
        names[0] = "all";
        System.arraycopy(reloads.names().toArray(String[]::new), 0, names, 1, reloads.names().size());
        return names;
    }

    private void reload(CommandSender sender, String target) {
        Scheduler.runGlobal(darkforest.plugin(), () -> {
            try {
                reloads.run(target);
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
