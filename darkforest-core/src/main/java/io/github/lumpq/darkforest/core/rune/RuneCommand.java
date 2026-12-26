package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.command.Targets;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

/** /darkforest rune: 룬 지급과 목록 */
public final class RuneCommand {
    private final DarkforestImpl darkforest;

    public RuneCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private RuneService runes() {
        if (darkforest.runeService() == null) throw new CommandException("룬 기능이 시작되지 않았습니다.");
        return darkforest.runeService();
    }

    public void build(Commands root) {
        Argument<List<Player>> players = Targets.players("플레이어");
        Argument<String> rune = Arguments.<String>custom("룬", (sender, input) -> {
            if (runes().create(input, 1) == null) throw new CommandException("없는 룬: " + input + ". 속성:등급 형식입니다. 예) flame:legendary");
            return input;
        }).suggests(ctx -> darkforest.runeService() == null ? List.of() : darkforest.runeService().book().ids());
        Argument<Integer> amount = Arguments.integer("수량", 1, 6400).suggests(ctx -> List.of("1", "16", "64")).optional(sender -> 1);
        root.sub("rune", node -> node.aliases("룬").description("룬 관리").permission(Access.VIEW)
                .sub("give", sub -> sub.permission(Access.GAME).aliases("지급").description("룬 지급. 룬은 속성:등급").argument(players).argument(rune).argument(amount).executes(ctx -> {
                    List<Player> targets = ctx.get(players);
                    String id = ctx.get(rune);
                    int count = ctx.get(amount);
                    for (Player target : targets) Scheduler.runOwned(darkforest.plugin(), target, () -> runes().give(target, id, count));
                    Reply.ok(ctx.sender(), Targets.describe(targets) + "에게 " + id + " 룬 " + count + "개를 지급했습니다.");
                }))
                .sub("list", sub -> sub.aliases("목록").description("룬 ID").executes(ctx -> {
                    RuneBook book = runes().book();
                    Reply.title(ctx.sender(), "룬 " + book.ids().size() + "종 (runes.yml)");
                    for (RuneBook.Element element : book.elements()) Reply.info(ctx.sender(), element.id() + " (" + element.name() + "): " + element.grades().stream().map(RuneBook.Grade::key).collect(Collectors.joining(", ")));
                })));
    }
}
