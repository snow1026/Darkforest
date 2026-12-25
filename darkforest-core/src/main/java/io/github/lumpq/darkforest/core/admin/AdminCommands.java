package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;

import java.util.List;
import java.util.UUID;

/** /darkforest maintenance, log, inspect */
public final class AdminCommands {
    private final DarkforestImpl darkforest;

    public AdminCommands(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    public void build(Commands root) {
        if (darkforest.maintenance() == null) return;
        Argument<String> reason = Arguments.greedy("이유").optional(sender -> "");
        root.sub("maintenance", node -> node.aliases("점검").description("점검 모드. 켜면 관리자만 접속 가능").permission(Access.GAME)
                .executes(ctx -> Reply.info(ctx.sender(), "점검 모드: " + (darkforest.maintenance().enabled() ? "켜짐" : "꺼짐")))
                .sub("on", sub -> sub.aliases("켜기").description("점검 시작").argument(reason).executes(ctx -> {
                    boolean done = darkforest.maintenance().set(true, ctx.get(reason));
                    Reply.result(ctx.sender(), done, done ? "점검 모드를 켰습니다. 잠시 뒤 관리자가 아닌 사람을 내보냅니다." : "이미 켜져 있습니다.");
                }))
                .sub("off", sub -> sub.aliases("끄기").description("점검 끝내기").executes(ctx -> {
                    boolean done = darkforest.maintenance().set(false, "");
                    Reply.result(ctx.sender(), done, done ? "점검 모드를 껐습니다." : "켜져 있지 않습니다.");
                })));

        Argument<String> filter = Arguments.greedy("검색").optional(sender -> "");
        root.sub("log", sub -> sub.aliases("기록").description("관리자 기록. 이름이나 내용으로 찾기").permission(Access.VIEW).argument(filter).executes(ctx -> {
            List<AuditLog.Entry> entries = darkforest.audit().recent(ctx.get(filter));
            Reply.title(ctx.sender(), "관리자 기록 " + entries.size() + "건 중 최근 " + Math.min(20, entries.size()) + "건");
            for (AuditLog.Entry entry : entries.stream().limit(20).toList().reversed()) Reply.info(ctx.sender(), entry.clock() + " " + entry.who() + ": " + entry.text());
        }));

        PlayerReport report = new PlayerReport(darkforest);
        Argument<String> player = Arguments.string("플레이어").suggests(ctx -> darkforest.records().all().stream().map(entry -> entry.getValue().name()).filter(name -> !name.isEmpty()).toList());
        root.sub("inspect", sub -> sub.aliases("조사").description("플레이어의 접속, 가문, 전투, 채굴 정보").permission(Access.VIEW).argument(player).executes(ctx -> {
            UUID id = report.find(ctx.get(player));
            if (id == null) throw new CommandException("접속한 적이 없는 플레이어입니다: " + ctx.get(player));
            Reply.title(ctx.sender(), report.name(id));
            for (PlayerReport.Section section : report.of(id)) {
                Reply.ok(ctx.sender(), section.title());
                section.lines().forEach(line -> Reply.info(ctx.sender(), "  " + line.getKey() + ": " + line.getValue()));
            }
        }));
    }
}
