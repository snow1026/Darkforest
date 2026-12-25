package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Supplier;

/** /darkforest family: 가문 관리 */
public final class FamilyCommand {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final FamilyService families;

    public FamilyCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = darkforest.familyService();
    }

    public void build(Commands root) {
        Argument<String> newFamily = Arguments.string("가문");
        Argument<String> family = Arguments.string("가문").suggests(ctx -> families.store().all().stream().map(FamilyData::familyName).toList());
        Argument<String> user = Arguments.string("userName").suggests(ctx -> darkforest.auth().store().all().stream().map(AuthUser::userName).toList());
        Argument<String> member = Arguments.string("userName").suggests(ctx -> {
            FamilyData data = families.store().byName(ctx.arg(0));
            return data == null ? List.of() : data.members();
        });
        Argument<String> text = Arguments.greedy("내용");
        Argument<Integer> count = Arguments.integer("인원", 0, 10000);

        root.sub("family", node -> node.description("가문 관리").permission("darkforest.admin")
                .sub("create", sub -> sub.aliases("생성").description("가문 생성").argument(newFamily).argument(user.optional())
                        .executes(ctx -> run(ctx.sender(), () -> families.create(ctx.get(newFamily), ctx.get(user)))))
                .sub("remove", sub -> sub.aliases("삭제").description("가문 삭제").argument(family)
                        .executes(ctx -> run(ctx.sender(), () -> families.remove(ctx.get(family)))))
                .sub("member", sub -> sub.aliases("멤버").description("멤버 추가. 리더를 지정하면 멤버로 강등").argument(family).argument(user)
                        .executes(ctx -> run(ctx.sender(), () -> families.addMember(ctx.get(family), ctx.get(user)))))
                .sub("leader", sub -> sub.aliases("리더").description("리더 지정").argument(family).argument(user)
                        .executes(ctx -> run(ctx.sender(), () -> families.setLeader(ctx.get(family), ctx.get(user)))))
                .sub("kick", sub -> sub.aliases("추방").description("멤버 추방").argument(family).argument(member)
                        .executes(ctx -> run(ctx.sender(), () -> families.removeMember(ctx.get(family), ctx.get(member)))))
                .sub("list", sub -> sub.aliases("목록").description("가문 목록").executes(ctx -> run(ctx.sender(), families::listFamilies)))
                .sub("info", sub -> sub.aliases("정보").description("가문 정보").argument(family)
                        .executes(ctx -> run(ctx.sender(), () -> families.info(ctx.get(family)))))
                .sub("settings", settings -> settings.description("가문 설정")
                        .sub("prefix", sub -> sub.description("이름 앞에 붙는 문자열. none 이면 제거").argument(family).argument(text)
                                .executes(ctx -> run(ctx.sender(), () -> families.setPrefix(ctx.get(family), ctx.get(text)))))
                        .sub("description", sub -> sub.description("가문 소개").argument(family).argument(text)
                                .executes(ctx -> run(ctx.sender(), () -> families.setDescription(ctx.get(family), ctx.get(text)))))
                        .sub("max-members", sub -> sub.description("최대 인원. 0 이면 기본값").argument(family).argument(count)
                                .executes(ctx -> run(ctx.sender(), () -> families.setMaxMembers(ctx.get(family), ctx.get(count)))))));
    }

    private void run(CommandSender sender, Supplier<FamilyService.Result> work) {
        Scheduler.runAsync(plugin, () -> {
            FamilyService.Result result = work.get();
            Scheduler.runFor(plugin, sender, () -> {
                for (String line : result.message().split("\n")) Reply.result(sender, result.ok(), line);
            });
        });
    }
}
