package io.github.lumpq.darkforest.core.council;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;

/** /darkforest vote: 가문 투표 보기, 시작, 참여 */
public final class VoteCommand {
    private final DarkforestImpl darkforest;
    private final VoteService votes;

    public VoteCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.votes = darkforest.votes();
    }

    public void build(Commands root) {
        Argument<Integer> number = Arguments.integer("번호", 1, Integer.MAX_VALUE).suggests(ctx -> ctx.player() == null ? List.of() : open(ctx.player()).stream().map(vote -> String.valueOf(vote.number())).toList());
        Argument<Integer> option = Arguments.integer("선택", 1, 25);
        Argument<String> member = Arguments.string("구성원").suggests(ctx -> {
            FamilyData family = ctx.player() == null ? null : darkforest.familyService().familyOf(ctx.player().getUniqueId());
            return family == null ? List.of() : family.members();
        });
        Argument<String> question = Arguments.greedy("질문 | 선택지, 선택지");
        root.sub("vote", node -> node.aliases("투표").description("가문 투표").playerOnly().executes(ctx -> list(ctx.player()))
                .sub("leader", sub -> sub.aliases("리더").description("리더를 바꾸는 투표 시작").argument(member).executes(ctx -> start(ctx.player(), "leader", ctx.get(member))))
                .sub("kick", sub -> sub.aliases("추방").description("구성원을 추방하는 투표 시작").argument(member).executes(ctx -> start(ctx.player(), "kick", ctx.get(member))))
                .sub("redeem", sub -> sub.aliases("재획득").description("파일런을 다시 얻으려고 추방할 사람을 정하는 투표 시작").executes(ctx -> start(ctx.player(), "redeem", "")))
                .sub("question", sub -> sub.aliases("질문").description("의견을 묻는 투표 시작. 예) 어디로 갈까? | 북쪽, 남쪽").argument(question).executes(ctx -> start(ctx.player(), "question", ctx.get(question))))
                .sub("cast", sub -> sub.aliases("선택").description("투표하기").argument(number).argument(option).executes(ctx -> {
                    VoteService.Result result = votes.cast(name(ctx.player()), find(ctx.player(), ctx.get(number)).id(), ctx.get(option) - 1);
                    Reply.result(ctx.sender(), result.ok(), result.message());
                }))
                .sub("cancel", sub -> sub.aliases("취소").description("투표 취소. 시작한 사람이나 리더만 가능").argument(number).executes(ctx -> {
                    VoteService.Result result = votes.cancel(name(ctx.player()), find(ctx.player(), ctx.get(number)).id(), ctx.player().hasPermission(Access.GAME));
                    Reply.result(ctx.sender(), result.ok(), result.message());
                })));
    }

    private String name(Player player) {
        String name = votes.nameOf(player);
        if (name == null) throw new CommandException("등록되지 않은 플레이어입니다.");
        return name;
    }

    private List<Vote> open(Player player) {
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        return family == null ? List.of() : votes.of(family.familyName());
    }

    private Vote find(Player player, int number) {
        return open(player).stream().filter(vote -> vote.number() == number).findFirst().orElseThrow(() -> new CommandException("진행 중인 투표를 찾을 수 없습니다. /darkforest vote 로 번호를 확인하세요."));
    }

    private void start(Player player, String type, String target) {
        VoteService.Result result = votes.start(name(player), type, target);
        Reply.result(player, result.ok(), result.message());
    }

    private void list(Player player) {
        List<Vote> open = open(player);
        if (open.isEmpty()) {
            Reply.info(player, "진행 중인 투표가 없습니다. 시작: /darkforest vote <leader|kick|redeem|question>");
            return;
        }
        for (Vote vote : open) {
            Reply.title(player, "#" + vote.number() + " " + votes.title(vote));
            List<String> lines = votes.lines(vote);
            for (int i = 0; i < lines.size(); i++) {
                TextUtil.send(player, "<click:run_command:'/darkforest vote cast " + vote.number() + " " + (i + 1) + "'><hover:show_text:'<gray>클릭하면 투표합니다'><white>" + Mini.escape(lines.get(i)) + "</hover></click>");
            }
            Reply.info(player, votes.turnout(vote) + ", " + Durations.format(Duration.ofMillis(Math.max(0, vote.endsAt() - System.currentTimeMillis()))) + " 남음");
        }
    }
}
