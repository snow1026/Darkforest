package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.command.CommandSender;

/** /darkforest end: 엔드 상태 확인과 개방 */
public final class EndCommand {
    private final EndAccess access;
    private final SettingsCommand settings;

    public EndCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.access = darkforest.endAccess();
        this.settings = settings;
    }

    public void build(Commands root) {
        root.sub("end", node -> node.description("엔드 개방 관리")
                .sub("status", sub -> sub.description("엔드 상태와 다음 개방 시각").executes(ctx -> status(ctx.sender())))
                .sub("open", sub -> sub.description("다음 정기 개방까지 강제로 열기").permission("darkforest.end.admin").executes(ctx -> {
                    access.open();
                    Reply.ok(ctx.sender(), "엔드를 강제로 개방했습니다. 다음 정기 개방 시각까지 유지됩니다.");
                }))
                .sub("reopen", sub -> sub.description("드래곤 처치로 인한 폐쇄 해제").permission("darkforest.end.admin").executes(ctx -> {
                    access.clearDragonClose();
                    Reply.ok(ctx.sender(), "드래곤 처치로 인한 엔드 폐쇄를 해제했습니다.");
                }))
                .sub("settings", sub -> settings.build(sub, "end", "darkforest.end.admin")));
    }

    private void status(CommandSender sender) {
        String state = switch (access.state()) {
            case OPEN -> "열림";
            case SCHEDULE_CLOSED -> "닫힘 (개방 시간 아님)";
            case DRAGON_CLOSED -> "닫힘 (드래곤 처치)";
        };
        Reply.title(sender, "엔드 상태: " + state + " / 다음 개방: " + access.nextOpeningText());
        long at = access.closeAtMillis();
        if (at > 0) Reply.info(sender, "폐쇄 예정까지: " + Math.max(0, (at - System.currentTimeMillis()) / 1000) + "초");
    }
}
