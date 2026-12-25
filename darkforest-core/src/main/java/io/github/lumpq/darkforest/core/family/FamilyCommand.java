package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.Targets;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/** /darkforest family: 가문 관리 */
public final class FamilyCommand {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final FamilyService families;
    private CompletableFuture<Void> last = CompletableFuture.completedFuture(null);

    public FamilyCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = darkforest.familyService();
    }

    public void build(Commands root) {
        Argument<String> newFamily = Arguments.string("가문");
        Argument<String> family = Arguments.string("가문").suggests(ctx -> families.store().all().stream().map(FamilyData::familyName).toList());
        Argument<List<String>> users = Targets.names("userName", this::nameOf, () -> families.identities().stream().map(Identity::name).toList());
        Argument<List<String>> members = Targets.names("userName", this::nameOf, List::of).suggests(ctx -> {
            FamilyData data = families.store().byName(ctx.arg(0));
            return data == null ? List.of() : data.members();
        });
        Argument<String> second = Arguments.string("가문2").suggests(ctx -> families.store().all().stream().map(FamilyData::familyName).toList());
        Argument<String> priority = Arguments.string("우선순위").suggests(ctx -> List.of(ctx.arg(0), ctx.arg(1))).optional();
        Argument<String> text = Arguments.greedy("내용");
        Argument<Integer> count = Arguments.integer("인원", 0, 10000);

        root.sub("family", node -> node.description("가문 관리").permission(Access.VIEW)
                .sub("create", sub -> sub.permission(Access.GAME).aliases("생성").description("가문 생성").argument(newFamily).argument(users.optional())
                        .executes(ctx -> {
                            String leader = ctx.get(users) == null ? null : Targets.single(ctx.get(users));
                            run(ctx.sender(), () -> families.create(ctx.get(newFamily), leader));
                        }))
                .sub("remove", sub -> sub.permission(Access.GAME).aliases("삭제").description("가문 삭제").argument(family)
                        .executes(ctx -> run(ctx.sender(), () -> families.remove(ctx.get(family)))))
                .sub("member", sub -> sub.permission(Access.GAME).aliases("멤버").description("멤버 추가. 리더를 지정하면 멤버로 강등").argument(family).argument(users)
                        .executes(ctx -> each(ctx.sender(), ctx.get(users), name -> families.addMember(ctx.get(family), name))))
                .sub("merge", sub -> sub.permission(Access.GAME).aliases("합병").description("두 가문을 합침. 마지막에 적은 가문이 남고 나머지 구성원이 그 가문의 멤버가 됨").argument(family).argument(second).argument(priority)
                        .executes(ctx -> run(ctx.sender(), () -> families.merge(ctx.get(family), ctx.get(second), ctx.get(priority)))))
                .sub("leader", sub -> sub.permission(Access.GAME).aliases("리더").description("리더 지정").argument(family).argument(users)
                        .executes(ctx -> {
                            String leader = Targets.single(ctx.get(users));
                            run(ctx.sender(), () -> families.setLeader(ctx.get(family), leader));
                        }))
                .sub("kick", sub -> sub.permission(Access.GAME).aliases("추방").description("멤버 추방").argument(family).argument(members)
                        .executes(ctx -> each(ctx.sender(), ctx.get(members), name -> families.removeMember(ctx.get(family), name))))
                .sub("list", sub -> sub.aliases("목록").description("가문 목록").executes(ctx -> run(ctx.sender(), families::listFamilies)))
                .sub("info", sub -> sub.aliases("정보").description("가문 정보").argument(family)
                        .executes(ctx -> run(ctx.sender(), () -> families.info(ctx.get(family)))))
                .sub("settings", settings -> settings.permission(Access.GAME).description("가문 설정")
                        .sub("prefix", sub -> sub.description("이름 앞에 붙는 문자열. none 이면 제거").argument(family).argument(text)
                                .executes(ctx -> run(ctx.sender(), () -> families.setPrefix(ctx.get(family), ctx.get(text)))))
                        .sub("description", sub -> sub.description("가문 소개").argument(family).argument(text)
                                .executes(ctx -> run(ctx.sender(), () -> families.setDescription(ctx.get(family), ctx.get(text)))))
                        .sub("max-members", sub -> sub.description("최대 인원. 0 이면 기본값").argument(family).argument(count)
                                .executes(ctx -> run(ctx.sender(), () -> families.setMaxMembers(ctx.get(family), ctx.get(count)))))));
    }

    private String nameOf(Player player) {
        Identity identity = families.identity(player.getUniqueId());
        return identity == null ? null : identity.name();
    }

    /** 연달아 입력한 명령어(콘솔, 명령 블록)가 입력한 순서대로 처리되게 함 */
    private synchronized void inOrder(Runnable work) {
        CompletableFuture<Void> before = last;
        CompletableFuture<Void> done = new CompletableFuture<>();
        last = done;
        before.whenComplete((ignored, error) -> Scheduler.runAsync(plugin, () -> {
            try {
                work.run();
            } finally {
                done.complete(null);
            }
        }));
    }

    /** 선택한 사람마다 차례로 실행하고 결과를 각각 알림 */
    private void each(CommandSender sender, List<String> names, Function<String, FamilyService.Result> work) {
        inOrder(() -> {
            List<FamilyService.Result> results = names.stream().map(work).toList();
            Scheduler.runFor(plugin, sender, () -> results.forEach(result -> Reply.result(sender, result.ok(), result.message())));
        });
    }

    private void run(CommandSender sender, Supplier<FamilyService.Result> work) {
        inOrder(() -> {
            FamilyService.Result result = work.get();
            Scheduler.runFor(plugin, sender, () -> {
                for (String line : result.message().split("\n")) Reply.result(sender, result.ok(), line);
            });
        });
    }
}
