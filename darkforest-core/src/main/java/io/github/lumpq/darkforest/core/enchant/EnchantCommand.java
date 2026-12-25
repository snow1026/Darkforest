package io.github.lumpq.darkforest.core.enchant;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.enchant.EnchantRollResult;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** /darkforest enchant: 랜덤 인챈트 창과 아이템 관리 */
public final class EnchantCommand {
    private final DarkforestImpl darkforest;
    private final SettingsCommand settings;
    private final EnchantEngine enchant;

    public EnchantCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.darkforest = darkforest;
        this.settings = settings;
        this.enchant = darkforest.enchantEngine();
    }

    public void build(Commands root) {
        Argument<Integer> slots = Arguments.integer("슬롯", 1, 100)
                .suggests(ctx -> IntStream.rangeClosed(1, darkforest.enchant().maxCapacity()).mapToObj(String::valueOf).toList());
        Argument<Enchantment> enchantment = Arguments.custom("인챈트", (sender, input) -> {
            Enchantment found = enchant.enchantmentOf(input);
            if (found == null) throw new CommandException("알 수 없는 인챈트: " + input);
            return found;
        }).suggests(ctx -> ctx.player() == null ? List.of() : ctx.player().getInventory().getItemInMainHand().getEnchantments()
                .keySet().stream().map(enchant::keyOf).toList());

        root.sub("enchant", node -> node.description("랜덤 인챈트")
                .sub("open", sub -> sub.description("랜덤 인챈트 창 열기").permission("darkforest.use").playerOnly()
                        .executes(ctx -> darkforest.enchant().open(ctx.player())))
                .sub("info", sub -> sub.description("손에 든 아이템의 슬롯과 고정 정보").playerOnly().executes(ctx -> info(ctx.player())))
                .sub("roll", sub -> admin(sub, "비용 없이 굴리기").executes(ctx -> {
                    ItemStack hand = held(ctx.player());
                    EnchantRollResult result = enchant.roll(hand);
                    ctx.player().getInventory().setItemInMainHand(hand);
                    Reply.ok(ctx.sender(), "굴렸습니다: 인챈트 " + result.added().size() + "개, 저주 " + result.curses().size() + "개"
                            + (result.grew() ? ", 슬롯 " + result.capacityBefore() + " → " + result.capacityAfter() : ""));
                }))
                .sub("setslots", sub -> admin(sub, "슬롯 수 설정").argument(slots).executes(ctx -> {
                    ItemStack hand = held(ctx.player());
                    enchant.setCapacity(hand, ctx.get(slots));
                    ctx.player().getInventory().setItemInMainHand(hand);
                    Reply.ok(ctx.sender(), "슬롯을 " + enchant.state(hand).capacity() + "개로 설정했습니다.");
                }))
                .sub("lock", sub -> admin(sub, "인챈트 고정. -p 를 붙이면 영구 고정").argument(enchantment).flag("p").executes(ctx ->
                        change(ctx.player(), hand -> enchant.lock(hand, ctx.get(enchantment), ctx.has("p")))))
                .sub("unlock", sub -> admin(sub, "고정 해제. 영구 고정도 해제").argument(enchantment).executes(ctx ->
                        change(ctx.player(), hand -> enchant.unlock(hand, ctx.get(enchantment)))))
                .sub("clear", sub -> admin(sub, "인챈트, 슬롯, 고정 초기화").executes(ctx -> change(ctx.player(), hand -> {
                    enchant.clear(hand);
                    return true;
                })))
                .sub("settings", sub -> settings.build(sub, "enchant", "darkforest.admin")));
    }

    private static Commands admin(Commands node, String description) {
        return node.description(description).permission("darkforest.admin").playerOnly();
    }

    private ItemStack held(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!enchant.isEnchantable(hand)) throw new CommandException("인챈트할 수 없는 아이템입니다.");
        return hand;
    }

    private void change(Player player, java.util.function.Predicate<ItemStack> action) {
        ItemStack hand = held(player);
        boolean changed = action.test(hand);
        if (changed) player.getInventory().setItemInMainHand(hand);
        Reply.result(player, changed, changed ? "적용했습니다." : "해당 인챈트가 없거나 이미 처리된 상태입니다.");
    }

    private void info(Player p) {
        ItemStack hand = held(p);
        EnchantEngine.State state = enchant.state(hand);
        boolean slots = enchant.config().display().showSlotCount() || p.hasPermission("darkforest.admin");
        Reply.title(p, "[" + hand.getType() + "]"
                + (slots ? " 슬롯 " + state.capacity() + "/" + enchant.config().count().max() + " ·" : "")
                + " 굴린 횟수 " + state.rolls() + " · 고정 " + state.locks().size() + "개");
        if (slots) Reply.info(p, String.format(Locale.ROOT, "다음 슬롯 확장 확률: %.2f%%  (남은 빈 슬롯 %d)",
                enchant.growthChance(hand, state), enchant.freeSlots(state)));
        for (String line : enchant.enchantLines(hand, state)) TextUtil.send(p, line);
    }
}
