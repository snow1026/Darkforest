package io.github.lumpq.darkforest.core.council;

import java.util.Locale;
import java.time.Instant;
import org.bukkit.Bukkit;
import io.github.lumpq.darkforest.family.event.FamilyVoteEndEvent;
import io.github.lumpq.darkforest.family.FamilyVote;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyHook;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.JsonFile;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 가문의 일을 투표로 정합니다. 접속하지 않은 사람은 가문 Discord 채널의 버튼으로, 접속한 사람은 /darkforest vote 로 참여합니다.
 * 설정은 team.yml 의 family.vote
 */
public final class VoteService implements FamilyHook {
    public static final List<String> TYPES = List.of("leader", "kick", "redeem", "question");

    public record Result(boolean ok, String message) {}

    private static final class State {
        int next = 1;
        List<Vote> votes = new ArrayList<>();
        /** 가문:종류 → 다시 시작할 수 있는 시각 */
        Map<String, Long> readyAt = new HashMap<>();
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final FamilyService families;
    private final Notice notice;
    private final JsonFile<State> file;
    private final State state;
    /** Discord에 처음 올리는 중인 투표와, 그사이 바뀐 투표 */
    private final java.util.Set<String> posting = new java.util.HashSet<>();
    private final java.util.Set<String> changed = new java.util.HashSet<>();

    public VoteService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = darkforest.familyService();
        this.notice = new Notice(plugin, "family.vote.messages");
        this.file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("info/votes.json"), State.class, State::new, plugin.getLogger());
        this.state = file.load();
        if (state.votes == null) state.votes = new ArrayList<>();
        if (state.readyAt == null) state.readyAt = new HashMap<>();
        state.votes.removeIf(vote -> vote == null || vote.id == null || vote.family == null || vote.options == null || vote.ballots == null || vote.decided == null);
        families.hook(this);
    }

    private FileConfiguration config() { return plugin.getConfig(); }
    public boolean enabled() { return config().getBoolean("family.vote.enabled", true) && families.enabled(); }
    public boolean enabled(String type) { return enabled() && config().getBoolean("family.vote.types." + type + ".enabled", true); }

    /** 종류마다 정한 값이 있으면 그 값, 없으면 공통 값 */
    private Object setting(String type, String key) {
        Object own = config().get("family.vote.types." + type + "." + key);
        return own != null ? own : config().get("family.vote." + key);
    }

    private double number(String type, String key, double fallback) { return setting(type, key) instanceof Number number ? number.doubleValue() : fallback; }
    private boolean flag(String type, String key) { return Boolean.TRUE.equals(setting(type, key)); }
    private long millis(String type, String key, String fallback) { return Durations.parse(String.valueOf(setting(type, key) == null ? fallback : setting(type, key)), Duration.ZERO).toMillis(); }

    private void save() { file.save(state); }
    private String text(String key, Var... vars) { return io.github.lumpq.darkforest.core.text.Mini.plain(notice.text(key, vars)); }
    private Result fail(String key, Var... vars) { return new Result(false, text(key, vars)); }

    // ------------------------------------------------------------ 조회
    public synchronized List<Vote> of(String family) {
        return state.votes.stream().filter(vote -> vote.family.equalsIgnoreCase(family)).sorted(Comparator.comparingInt(vote -> vote.number)).toList();
    }

    public synchronized Vote byId(String id) { return state.votes.stream().filter(vote -> vote.id.equals(id)).findFirst().orElse(null); }

    /** 투표할 수 있는 사람. 승인은 리더만, 추방 투표는 설정에 따라 대상을 뺌 */
    List<String> voters(Vote vote, FamilyData family) {
        if (vote.approval) return family.leader() == null ? List.of() : List.of(family.leader());
        boolean without = vote.type.equals("kick") && !flag("kick", "target-can-vote");
        return family.participants().stream().filter(name -> !without || !name.equalsIgnoreCase(vote.target)).toList();
    }

    public String title(Vote vote) { return vote.approval ? text("approval-title", Var.text("question", vote.question), Var.text("result", String.join(", ", vote.decided))) : vote.question; }

    /** 선택지마다 한 줄. 설정에 따라 표의 수와 이름을 보여 줌 */
    public synchronized List<String> lines(Vote vote) {
        FamilyData family = families.store().byName(vote.family);
        List<String> voters = family == null ? List.of() : voters(vote, family);
        boolean counts = config().getBoolean("family.vote.show-counts", true);
        boolean names = config().getBoolean("family.vote.show-voters", false);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < vote.options.size(); i++) {
            int option = i;
            String who = names ? String.join(", ", voters.stream().filter(name -> vote.ballots.getOrDefault(Vote.key(name), -1) == option).toList()) : "";
            out.add((i + 1) + ". " + vote.options.get(i).label() + (counts ? " — " + vote.count(i, voters) + "표" : "") + (who.isEmpty() ? "" : " (" + who + ")"));
        }
        return out;
    }

    public synchronized String turnout(Vote vote) {
        FamilyData family = families.store().byName(vote.family);
        List<String> voters = family == null ? List.of() : voters(vote, family);
        return text("turnout", Var.text("voted", vote.voted(voters)), Var.text("voters", voters.size()));
    }

    // ------------------------------------------------------------ 시작
    /**
     * @param starter 시작하는 사람의 등록 이름
     * @param target leader 와 kick 의 대상, question 의 "질문 | 선택지, 선택지"
     */
    public Result start(String starter, String type, String target) {
        FamilyData family = families.store().containing(starter);
        if (!TYPES.contains(type) || !enabled(type)) return fail("disabled");
        if (family == null) return fail("no-family");
        boolean leader = family.isLeader(starter);
        if (!leader && !"member".equalsIgnoreCase(String.valueOf(setting(type, "starter")))) return fail("leader-only");
        String input = target == null ? "" : target.strip();
        Vote vote = new Vote();
        vote.type = type;
        switch (type) {
            case "leader", "kick" -> {
                String member = family.members().stream().filter(name -> name.equalsIgnoreCase(input)).findFirst().orElse(null);
                if (member == null) return fail("no-member", Var.text("player", input));
                vote.target = member;
                vote.question = text("question-" + type, Var.text("player", member));
                vote.options = yesNo("agree", "disagree", member);
            }
            case "redeem" -> {
                String refusal = darkforest.pylonService() == null ? "disabled" : darkforest.pylonService().redeem().voteRefusal(family);
                if (refusal != null) return new Result(false, refusal);
                vote.question = text("question-redeem", Var.text("count", darkforest.pylonService().redeem().expelCount()));
                vote.options = new ArrayList<>(family.members().stream().map(name -> new Vote.Option(name, name)).toList());
            }
            default -> {
                String[] parts = input.split("\\|", 2);
                vote.question = parts[0].strip();
                List<String> options = parts.length < 2 ? List.of() : Arrays.stream(parts[1].split(",")).map(String::strip).filter(option -> !option.isEmpty()).distinct().toList();
                if (vote.question.isEmpty() || vote.question.length() > 200 || options.size() == 1 || options.size() > 10 || options.stream().anyMatch(option -> option.length() > 60)) return fail("question-usage");
                vote.options = options.isEmpty() ? yesNo("agree", "disagree", "") : new ArrayList<>(options.stream().map(option -> new Vote.Option(option, "")).toList());
            }
        }
        if (vote.options.size() > 25) return fail("too-many"); // Discord 메시지 하나의 버튼 수
        long now = System.currentTimeMillis();
        synchronized (this) {
            List<Vote> open = of(family.familyName());
            if (open.size() >= Math.max(1, config().getInt("family.vote.max-open", 3))) return fail("too-many");
            if (!type.equals("question") && open.stream().anyMatch(other -> other.type.equals(type))) return fail("already");
            String key = Vote.key(family.familyName()) + ":" + type;
            long wait = state.readyAt.getOrDefault(key, 0L) - now;
            if (wait > 0) return fail("cooldown", Var.text("time", Durations.format(Duration.ofSeconds((wait + 999) / 1000))));
            vote.id = UUID.randomUUID().toString().substring(0, 8);
            vote.number = state.next++;
            vote.family = family.familyName();
            vote.starter = starter;
            vote.createdAt = now;
            vote.endsAt = now + Math.max(60_000, millis(type, "duration", "12h"));
            state.readyAt.values().removeIf(at -> at < now);
            state.readyAt.put(key, now + millis(type, "cooldown", "0"));
            state.votes.add(vote);
            save();
        }
        Var[] vars = {Var.text("player", starter), Var.text("question", vote.question), Var.text("number", vote.number), Var.text("time", Durations.format(Duration.ofMillis(vote.endsAt - now)))};
        notice.send(families.online(family), "started", vars);
        post(vote);
        return new Result(true, text("started-self", vars));
    }

    private List<Vote.Option> yesNo(String yes, String no, String target) {
        return new ArrayList<>(List.of(new Vote.Option(text(yes), target), new Vote.Option(text(no), "")));
    }

    // ------------------------------------------------------------ 투표
    /** @param voter 등록 이름. @param option 0부터 */
    public Result cast(String voter, String id, int option) {
        Vote vote;
        String label;
        synchronized (this) {
            vote = byId(id);
            FamilyData family = vote == null ? null : families.store().byName(vote.family);
            if (family == null || !family.contains(voter)) return fail("not-found");
            if (voters(vote, family).stream().noneMatch(voter::equalsIgnoreCase)) return fail(vote.approval ? "leader-only" : "cannot-vote");
            if (option < 0 || option >= vote.options.size()) return fail("not-found");
            if (!config().getBoolean("family.vote.allow-change", true) && vote.ballots.containsKey(Vote.key(voter))) return fail("no-change");
            vote.ballots.put(Vote.key(voter), option);
            label = vote.options.get(option).label();
            save();
        }
        post(vote);
        return new Result(true, text("cast", Var.text("option", label)));
    }

    /** 시작한 사람이나 리더, 관리자가 취소 */
    public Result cancel(String who, String id, boolean admin) {
        Vote vote;
        synchronized (this) {
            vote = byId(id);
            FamilyData family = vote == null ? null : families.store().byName(vote.family);
            if (vote == null || !admin && (family == null || !family.contains(who))) return fail("not-found");
            if (!admin && !family.isLeader(who) && !vote.starter.equalsIgnoreCase(who)) return fail("leader-only");
            state.votes.remove(vote);
            save();
        }
        close(vote, "cancelled", text("cancelled", Var.text("question", vote.question)));
        return new Result(true, text("cancelled", Var.text("question", vote.question)));
    }

    // ------------------------------------------------------------ 마감
    /** 1초마다 전역 작업에서 호출. 시간이 끝났거나 모두 투표한 것을 마감 */
    public void tick() {
        if (!enabled()) return;
        long now = System.currentTimeMillis();
        List<Vote> ended = new ArrayList<>();
        synchronized (this) {
            for (Vote vote : List.copyOf(state.votes)) {
                FamilyData family = families.store().byName(vote.family);
                if (family == null) {
                    state.votes.remove(vote);
                    save();
                    continue;
                }
                List<String> voters = voters(vote, family);
                boolean all = !voters.isEmpty() && vote.voted(voters) == voters.size() && (vote.approval || config().getBoolean("family.vote.end-when-all-voted", true));
                if (now >= vote.endsAt || all) ended.add(vote);
            }
        }
        ended.forEach(this::finish);
    }

    private void finish(Vote vote) {
        FamilyData family = families.store().byName(vote.family);
        if (family == null) return;
        Vote.Outcome outcome;
        List<String> targets;
        boolean waiting;
        synchronized (this) {
            if (!state.votes.contains(vote)) return;
            if (vote.approval) {
                boolean yes = vote.count(0, voters(vote, family)) > 0;
                outcome = yes ? new Vote.Outcome(List.of(0), "") : new Vote.Outcome(List.of(), "refused");
                targets = List.copyOf(vote.decided);
                waiting = false;
            } else {
                int picks = vote.type.equals("redeem") ? Math.max(1, darkforest.pylonService().redeem().expelCount()) : 1;
                String tie = "leader".equalsIgnoreCase(config().getString("family.vote.tie", "leader")) ? family.leader() : null;
                outcome = vote.tally(voters(vote, family), number(vote.type, "quorum", 50), number(vote.type, "pass", 0), picks, tie);
                targets = outcome.winners().stream().map(vote.options::get).map(option -> option.target().isEmpty() ? option.label() : option.target()).toList();
                waiting = outcome.passed() && flag(vote.type, "leader-approval") && family.leader() != null && !vote.type.equals("leader") && !vote.type.equals("question");
            }
            if (waiting) {
                vote.approval = true;
                vote.decided = new ArrayList<>(targets);
                vote.options = yesNo("approve", "refuse", "");
                vote.ballots = new HashMap<>();
                vote.endsAt = System.currentTimeMillis() + Math.max(60_000, millis(vote.type, "approval-duration", "12h"));
            } else state.votes.remove(vote);
            save();
        }
        if (waiting) {
            Var[] vars = {Var.text("question", vote.question), Var.text("result", String.join(", ", targets)), Var.text("number", vote.number)};
            notice.send(families.online(family), "approval", vars);
            post(vote);
            return;
        }
        if (outcome.passed()) apply(vote, family, targets);
        else done(vote, family, text("failed", Var.text("question", vote.question), Var.text("reason", text("reason-" + outcome.reason()))), "failed", outcome.reason());
    }

    /** 결정한 일을 실행한 뒤 결과를 알림. 가문 파일을 다루므로 비동기로 실행 */
    private void apply(Vote vote, FamilyData family, List<String> targets) {
        Scheduler.runAsync(plugin, () -> {
            String error = switch (vote.type) {
                case "leader" -> message(families.changeLeader(vote.family, vote.target));
                case "kick" -> message(families.removeMember(vote.family, vote.target));
                case "redeem" -> darkforest.pylonService().redeem().byVote(vote.family, targets);
                default -> null;
            };
            if (error != null) done(vote, family, text("not-applied", Var.text("question", vote.question), Var.text("reason", error)), "not-applied", error);
            else done(vote, family, text("passed", Var.text("question", vote.question), Var.text("result", String.join(", ", targets))), "passed", String.join(", ", targets));
        });
    }

    private static String message(FamilyService.Result result) { return result.ok() ? null : result.message(); }

    private void done(Vote vote, FamilyData before, String summary, String key, String detail) {
        FamilyData now = families.store().byName(vote.family);
        List<Player> to = new ArrayList<>(families.online(before)); // 추방된 사람에게도 결과를 알림
        if (now != null) for (Player player : families.online(now)) if (!to.contains(player)) to.add(player);
        notice.send(to, key, Var.text("question", vote.question), Var.text("result", detail), Var.text("reason", key.equals("failed") ? text("reason-" + detail) : detail));
        close(vote, key, summary);
    }

    // ------------------------------------------------------------ Discord
    private boolean discord() { return config().getBoolean("family.vote.discord.enabled", true) && darkforest.auth() != null && families.linked(); }

    private void post(Vote vote) {
        if (!discord()) return;
        synchronized (this) {
            if (vote.messageId.isBlank() && !posting.add(vote.id)) { // 처음 올리는 중이면 끝난 뒤에 고침
                changed.add(vote.id);
                return;
            }
        }
        darkforest.auth().postVote(vote, (channel, message) -> {
            boolean again;
            synchronized (this) {
                posting.remove(vote.id);
                again = changed.remove(vote.id) && message != null;
                if (message != null) {
                    vote.channelId = channel;
                    vote.messageId = message;
                    save();
                }
            }
            if (message != null && vote.closed != null) darkforest.auth().closeVote(vote, vote.outcome, vote.closed, false);
            else if (again) post(vote);
        });
    }

    /** 공개 API에 보여 줄 사본 */
    public synchronized FamilyVote view(Vote vote) {
        return new FamilyVote(vote.id, vote.family, vote.type, vote.question, vote.starter, vote.options.stream().map(Vote.Option::label).toList(), Instant.ofEpochMilli(vote.endsAt), vote.approval);
    }

    private void close(Vote vote, String outcome, String summary) {
        FamilyVoteEndEvent event = new FamilyVoteEndEvent(view(vote), FamilyVoteEndEvent.Result.valueOf(outcome.toUpperCase(Locale.ROOT).replace('-', '_')));
        Scheduler.runGlobal(plugin, () -> Bukkit.getPluginManager().callEvent(event));
        vote.outcome = outcome;
        vote.closed = summary;
        if (discord()) darkforest.auth().closeVote(vote, outcome, summary, true);
    }

    /** 봇이 연결되면 꺼 둔 동안 올리지 못한 투표를 올림 */
    public void botReady() {
        List<Vote> votes;
        synchronized (this) {
            votes = List.copyOf(state.votes);
        }
        votes.forEach(this::post);
    }

    /** 플레이어의 등록 이름. 없으면 null */
    String nameOf(Player player) {
        Identity identity = families.identity(player.getUniqueId());
        return identity == null ? null : identity.name();
    }

    // ------------------------------------------------------------ 가문 변경
    private void drop(String family) {
        synchronized (this) {
            if (state.votes.removeIf(vote -> vote.family.equalsIgnoreCase(family))) save();
        }
    }

    @Override public void merged(FamilyData kept, FamilyData absorbed) { drop(absorbed.familyName()); }
    @Override public void removed(FamilyData family) { drop(family.familyName()); }
}
