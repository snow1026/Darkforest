package io.github.lumpq.darkforest.core.backup;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;

import java.io.IOException;

/** /darkforest backup: 백업 만들기, 목록, 복원 예약 */
public final class BackupCommand {
    private final DarkforestImpl darkforest;

    public BackupCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    public void build(Commands root) {
        BackupService backups = darkforest.backups();
        Argument<String> name = Arguments.string("백업").suggests(ctx -> backups.list().stream().map(BackupArchive.Entry::name).toList());
        Argument<String> scope = Arguments.choice("범위", "data", "all").optional(sender -> "data");
        Argument<String> family = Arguments.string("가문").suggests(ctx -> {
            try {
                return darkforest.familyRestore().families(ctx.arg(0));
            } catch (IOException e) {
                return java.util.List.of();
            }
        });
        Argument<String> part = Arguments.choice("내용", "storage", "all").optional(sender -> "storage");
        root.sub("backup", node -> node.description("데이터 백업과 복원").permission(Access.VIEW)
                .sub("create", sub -> sub.permission(Access.GAME).aliases("생성").description("지금 백업").executes(ctx -> backups.create(BackupService.Kind.MANUAL).whenComplete((entry, error) ->
                        Scheduler.runFor(darkforest.plugin(), ctx.sender(), () -> Reply.result(ctx.sender(), error == null,
                                error == null ? "백업을 만들었습니다: " + entry.name() : "백업을 만들지 못했습니다: " + error.getMessage())))))
                .sub("list", sub -> sub.aliases("목록").description("백업 목록").executes(ctx -> {
                    var list = backups.list();
                    Reply.title(ctx.sender(), "백업 " + list.size() + "개" + (backups.scheduled() == null ? "" : ", 복원 예약: " + backups.scheduled()));
                    for (BackupArchive.Entry entry : list.stream().limit(20).toList()) Reply.info(ctx.sender(), entry.name() + " (" + Math.max(1, entry.size() / 1024) + "KB)");
                }))
                .sub("restore", sub -> sub.permission(Access.SETTINGS).aliases("복원").description("다음에 서버를 켤 때 복원. data: 게임 데이터만, all: 설정 파일까지").argument(name).argument(scope).executes(ctx -> {
                    try {
                        backups.schedule(ctx.get(name), ctx.get(scope).equals("all"));
                    } catch (IOException e) {
                        throw new CommandException(e.getMessage());
                    }
                    Reply.ok(ctx.sender(), "서버를 껐다 켜면 " + ctx.get(name) + " 을(를) 복원합니다. 취소: /darkforest backup cancel");
                }))
                .sub("family", sub -> sub.permission(Access.SETTINGS).aliases("가문").description("서버를 끄지 않고 가문 하나만 되돌림. storage: 창고 내용만, all: 구성원·파일런·선물까지").argument(name).argument(family).argument(part).executes(ctx -> {
                    Reply.info(ctx.sender(), "지금 상태를 백업한 뒤 되돌립니다.");
                    darkforest.familyRestore().restore(ctx.get(name), ctx.get(family), ctx.get(part).equals("all")).whenComplete((result, error) -> Scheduler.runFor(darkforest.plugin(), ctx.sender(), () ->
                            Reply.result(ctx.sender(), error == null && result.ok(), error == null ? result.message() : "되돌리지 못했습니다: " + error.getMessage())));
                }))
                .sub("cancel", sub -> sub.permission(Access.SETTINGS).aliases("취소").description("복원 예약 취소").executes(ctx -> {
                    try {
                        boolean cancelled = backups.cancel();
                        Reply.result(ctx.sender(), cancelled, cancelled ? "복원 예약을 취소했습니다." : "예약된 복원이 없습니다.");
                    } catch (IOException e) {
                        throw new CommandException(e.getMessage());
                    }
                })));
    }
}
