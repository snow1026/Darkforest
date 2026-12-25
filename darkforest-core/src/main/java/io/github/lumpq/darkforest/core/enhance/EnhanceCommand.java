package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.enhance.lore.LoreParser;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.darkforest.enhance.*;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** /darkforest enhance: 강화 창, 아이템 지급, 강화 단계 관리 */
public final class EnhanceCommand {
    private final DarkforestImpl darkforest;
    private final SettingsCommand settings;
    private final EnhanceEngine enhance;

    public EnhanceCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.darkforest = darkforest;
        this.settings = settings;
        this.enhance = darkforest.enhanceEngine();
    }

    public void build(Commands root) {
        Argument<Player> player = Arguments.player("플레이어");
        Argument<String> item = Arguments.string("아이템").suggests(ctx -> List.copyOf(darkforest.items().ids()));
        Argument<Integer> amount = Arguments.integer("수량", 1, 6400).suggests(ctx -> List.of("1", "16", "64")).optional(sender -> 1);
        Argument<Integer> level = Arguments.integer("단계", 0, 1000).suggests(ctx -> {
            EnhanceConfig.Rule rule = ctx.player() == null ? null : enhance.ruleOf(ctx.player().getInventory().getItemInMainHand());
            return IntStream.rangeClosed(0, rule == null ? enhance.config().maxLevel() : rule.maxLevel()).mapToObj(String::valueOf).toList();
        });

        root.sub("enhance", node -> node.description("장비 강화")
                .sub("open", sub -> sub.description("강화 창 열기").permission("darkforest.use").playerOnly()
                        .executes(ctx -> darkforest.enhance().open(ctx.player())))
                .sub("info", sub -> admin(sub, "손에 든 아이템의 강화 정보").playerOnly().executes(ctx -> info(ctx.player())))
                .sub("give", sub -> admin(sub, "커스텀 아이템 지급").argument(player).argument(item).argument(amount).executes(ctx -> {
                    Player target = ctx.get(player);
                    String id = ctx.get(item);
                    if (enhance.costs().items().get(id) == null) throw new CommandException("정의되지 않은 커스텀 아이템: " + id);
                    int count = ctx.get(amount);
                    Scheduler.runOwned(darkforest.plugin(), target, () -> darkforest.items().give(target, id, count));
                    Reply.ok(ctx.sender(), target.getName() + " 에게 " + id + " x" + count + " 지급");
                }))
                .sub("setlevel", sub -> admin(sub, "손에 든 아이템의 강화 단계 설정").playerOnly().argument(level).executes(ctx -> {
                    ItemStack hand = held(ctx.player());
                    enhance.setLevel(hand, ctx.get(level));
                    ctx.player().getInventory().setItemInMainHand(hand);
                    Reply.ok(ctx.sender(), "강화 단계를 " + enhance.getLevel(hand) + "(으)로 설정했습니다.");
                }))
                .sub("refresh", sub -> admin(sub, "손에 든 아이템의 lore 갱신").playerOnly().executes(ctx -> {
                    ItemStack hand = held(ctx.player());
                    boolean changed = enhance.refresh(hand);
                    if (changed) ctx.player().getInventory().setItemInMainHand(hand);
                    Reply.info(ctx.sender(), changed ? "lore 를 갱신했습니다." : "갱신할 내용이 없습니다.");
                }))
                .sub("settings", sub -> settings.build(sub, "enhance", "darkforest.admin")));
    }

    private static Commands admin(Commands node, String description) {
        return node.description(description).permission("darkforest.admin");
    }

    private ItemStack held(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!enhance.isEnhanceable(hand)) throw new CommandException("강화할 수 없는 아이템입니다.");
        return hand;
    }

    private void info(Player p) {
        ItemStack hand = held(p);
        EnhanceConfig.Rule rule = enhance.ruleOf(hand);
        int level = enhance.getLevel(hand);
        Reply.title(p, "[" + hand.getType() + "] 그룹 " + rule.name() + " · " + level + "/" + rule.maxLevel() + "강");

        List<String> stats = new ArrayList<>();
        for (EnhanceStat stat : darkforest.enhance().stats()) {
            Active active = stat.active(rule, level);
            if (active != null) stats.add(stat.id() + " = " + number(active.value()));
        }
        String skills = darkforest.enhance().skills().stream().filter((EnhanceSkill skill) -> skill.active(rule, level) != null)
                .map(EnhanceEffect::id).collect(Collectors.joining(", "));
        Reply.info(p, "능력치: " + (stats.isEmpty() ? "-" : String.join(", ", stats)));
        Reply.info(p, "특수 능력: " + (skills.isEmpty() ? "-" : skills));

        EnhanceChance chance = darkforest.enhance().chance(hand);
        if (chance != null) {
            Reply.info(p, String.format(Locale.ROOT, "다음 강화(%d강): 성공 %s%% / 실패 %s%% / 하락 %s%% / 파괴 %s%%", level + 1,
                    number(chance.success()), number(chance.fail()), number(chance.down()), number(chance.destroy())));
        }
    }

    private static String number(double value) { return LoreParser.number(value, 2, false, false); }
}
