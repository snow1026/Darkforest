package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.command.Targets;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.List;

/** /darkforest pylon: 파일런 관리 */
public final class PylonCommand {
    private final DarkforestImpl darkforest;
    private final SettingsCommand settings;
    private final PylonService pylons;

    public PylonCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.settings = settings;
        this.darkforest = darkforest;
        this.pylons = darkforest.pylonService();
    }

    public void build(Commands root) {
        Argument<List<Player>> players = Targets.players("플레이어");
        Argument<Integer> amount = Arguments.integer("수량", 1, 64).optional(sender -> 1);
        // 파일런이 하나도 없으면 메뉴를 열 수 없으므로 명령어로도 제공
        root.sub("redeem", sub -> sub.aliases("재획득").description("구성원을 추방하고 잃은 파일런을 다시 얻기").playerOnly().executes(ctx -> pylons.redeem().use(ctx.player())));
        root.sub("pylon", node -> node.description("파일런 관리").permission(Access.VIEW)
                .sub("list", sub -> sub.aliases("목록").description("설치된 파일런").executes(ctx -> {
                    List<PylonData> all = pylons.all();
                    Reply.title(ctx.sender(), "파일런 " + all.size() + "개");
                    for (PylonData pylon : all) Reply.info(ctx.sender(), pylon.family + ": " + pylon.world + " " + pylon.coordinates() + (pylon.active ? " (활성)" : " (비활성)"));
                    for (PylonData decoy : pylons.decoys().all()) Reply.info(ctx.sender(), decoy.family + " 미끼: " + decoy.world + " " + decoy.coordinates() + (decoy.active ? " (켜짐)" : " (꺼짐)"));
                }))
                .sub("give", sub -> sub.permission(Access.GAME).aliases("지급").description("파일런 지급").argument(players).argument(amount).executes(ctx -> {
                    List<Player> targets = ctx.get(players);
                    int count = ctx.get(amount);
                    for (Player target : targets) Scheduler.runOwned(darkforest.plugin(), target, () -> pylons.give(target, count));
                    Reply.ok(ctx.sender(), Targets.describe(targets) + "에게 파일런 " + count + "개를 지급했습니다.");
                }))
                .sub("remove", sub -> sub.permission(Access.GAME).aliases("제거").description("바라보는 파일런을 합병 없이 제거").playerOnly().executes(ctx -> {
                    Block block = ctx.player().getTargetBlockExact(6);
                    PylonData decoy = block == null ? null : pylons.decoys().at(block);
                    if (decoy != null) {
                        pylons.decoys().remove(decoy);
                        Reply.ok(ctx.sender(), decoy.family + " 가문의 미끼 파일런을 제거했습니다.");
                        return;
                    }
                    PylonData pylon = block == null ? null : pylons.at(block);
                    if (pylon == null) {
                        Reply.fail(ctx.sender(), "6칸 안에 있는 파일런을 바라보세요.");
                        return;
                    }
                    pylons.remove(pylon);
                    Reply.ok(ctx.sender(), pylon.family + " 가문의 파일런을 제거했습니다.");
                }))
                .sub("settings", sub -> settings.build(sub, "pylon", Access.SETTINGS)));
    }
}
