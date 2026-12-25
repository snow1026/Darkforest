package io.github.lumpq.darkforest.core.item;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.command.Targets;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.entity.Player;

import java.util.List;

/** /darkforest item: items.yml 의 커스텀 아이템 지급과 회수 */
public final class ItemCommand {
    private final DarkforestImpl darkforest;
    private final SettingsCommand settings;

    public ItemCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.settings = settings;
        this.darkforest = darkforest;
    }

    public void build(Commands root) {
        Argument<List<Player>> players = Targets.players("플레이어");
        Argument<String> item = Arguments.<String>custom("아이템", (sender, input) -> {
            if (darkforest.items().create(input, 1) == null) throw new CommandException("정의되지 않은 커스텀 아이템: " + input);
            return input;
        }).suggests(ctx -> List.copyOf(darkforest.items().ids()));
        Argument<Integer> amount = Arguments.integer("수량", 1, 6400).suggests(ctx -> List.of("1", "16", "64")).optional(sender -> 1);

        root.sub("item", node -> node.description("커스텀 아이템 관리").permission(Access.VIEW)
                .sub("give", sub -> sub.permission(Access.GAME).aliases("지급").description("커스텀 아이템 지급. @a 같은 선택자 사용 가능").argument(players).argument(item).argument(amount).executes(ctx -> {
                    List<Player> targets = ctx.get(players);
                    String id = ctx.get(item);
                    int count = ctx.get(amount);
                    for (Player target : targets) Scheduler.runOwned(darkforest.plugin(), target, () -> darkforest.items().give(target, id, count));
                    Reply.ok(ctx.sender(), Targets.describe(targets) + "에게 " + id + " " + count + "개를 지급했습니다.");
                }))
                .sub("take", sub -> sub.permission(Access.GAME).aliases("회수").description("인벤토리의 커스텀 아이템 회수. 모자라면 가진 만큼만").argument(players).argument(item).argument(amount).executes(ctx -> {
                    List<Player> targets = ctx.get(players);
                    String id = ctx.get(item);
                    int count = ctx.get(amount);
                    for (Player target : targets) Scheduler.runOwned(darkforest.plugin(), target, () -> {
                        int taken = Math.min(count, darkforest.items().count(target, id));
                        if (taken > 0) darkforest.items().take(target, id, taken);
                        Scheduler.runFor(darkforest.plugin(), ctx.sender(), () -> Reply.result(ctx.sender(), taken > 0, target.getName() + ": " + id + " " + taken + "개 회수"));
                    });
                }))
                .sub("list", sub -> sub.aliases("목록").description("커스텀 아이템 ID").executes(ctx -> {
                    Reply.title(ctx.sender(), "커스텀 아이템 " + darkforest.items().ids().size() + "개 (items.yml)");
                    Reply.info(ctx.sender(), String.join(", ", darkforest.items().ids()));
                }))
                .sub("settings", sub -> settings.build(sub, "item", Access.SETTINGS)));
    }
}
