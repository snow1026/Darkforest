package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.admin.AdminWindow.Button;
import io.github.lumpq.darkforest.core.backup.BackupArchive;
import io.github.lumpq.darkforest.core.backup.BackupService;
import io.github.lumpq.darkforest.core.command.Reloads;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.pylon.PylonData;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.team.GameService;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** /darkforest admin: 게임, 가문, 파일런, 사망 제한, 백업, 설정을 한곳에서 관리하는 화면 */
public final class AdminMenu {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm:ss");

    private final DarkforestImpl darkforest;
    private final AdminWindow window;
    private final Reloads reloads;
    private final SettingsMenu settings;

    public AdminMenu(DarkforestImpl darkforest, Reloads reloads, SettingsCommand settings) {
        this.darkforest = darkforest;
        this.window = new AdminWindow(darkforest);
        this.reloads = reloads;
        this.settings = new SettingsMenu(darkforest, window, reloads, settings, this::open);
    }

    private Button button(SnowItem icon, Consumer<Player> action) { return new Button(icon, click -> window.later(click.player(), action)); }

    // ------------------------------------------------------------ 첫 화면
    public void open(Player player) {
        Map<Integer, Button> buttons = new LinkedHashMap<>();
        GameService game = darkforest.gameService();
        buttons.put(21, button(window.icon(player, Material.COMPARATOR, "settings", "<#bfe3ff>설정", "<gray>모든 yml 값을 창에서 바꿉니다."), settings::open).needs(Access.SETTINGS));
        if (darkforest.familyService() != null) buttons.put(13, button(window.icon(player, Material.WHITE_BANNER, "family", "<#bfe3ff>가문", "<gray>가문 <white>" + darkforest.familyService().store().all().size() + "개"), viewer -> families(viewer, 0)));
        if (darkforest.pylonService() != null) buttons.put(14, button(window.icon(player, Material.BEACON, null, "<#bfe3ff>파일런", "<gray>설치됨 <white>" + darkforest.pylonService().all().size() + "개"), viewer -> pylons(viewer, 0)));
        if (game != null) {
            buttons.put(16, button(window.icon(player, Material.SKELETON_SKULL, "death", "<#bfe3ff>사망 제한", "<gray>접속이 막힌 사람 <white>" + game.banned().size() + "명"), viewer -> deaths(viewer, 0)));
            buttons.put(11, button(window.icon(player, Material.IRON_SWORD, "game", "<#bfe3ff>팀 게임", game.paused() ? "<yellow>멈춤" : game.running() ? "<green>진행 중" : "<gray>진행 중이 아님"), this::game));
            buttons.put(12, button(window.icon(player, game.paused() ? Material.LIME_DYE : Material.ORANGE_DYE, "pause", game.paused() ? "<green>게임 다시 시작" : "<#ffd98f>게임 일시정지", !game.running() ? "<gray>진행 중인 게임이 없습니다." : game.paused() ? "<gray>멈춰 있던 시간만큼 모든 시간을 미룹니다." : "<gray>피해, 건축, 사망 제한 시간을 멈춥니다."), viewer -> pause(viewer, this::open)).needs(Access.GAME));
        }
        buttons.put(15, button(window.icon(player, Material.SPYGLASS, "players", "<#bfe3ff>플레이어 조사", "<gray>접속, 가문, 전투, 채굴 기록을 봅니다."), viewer -> players(viewer, 0)));
        buttons.put(19, button(window.icon(player, Material.WRITABLE_BOOK, "log", "<#bfe3ff>관리자 기록", "<gray>누가 무엇을 바꿨는지 봅니다."), viewer -> logs(viewer, "", 0)));
        boolean closed = darkforest.maintenance().enabled();
        buttons.put(24, button(window.icon(player, Material.IRON_DOOR, "maintenance", closed ? "<green>점검 끝내기" : "<#ffd98f>점검 모드", closed ? "<yellow>지금은 관리자만 접속할 수 있습니다." : "<gray>관리자만 접속할 수 있게 합니다."), this::maintenance).needs(Access.GAME));
        buttons.put(22, button(window.icon(player, Material.CLOCK, "hours", "<#bfe3ff>운영 시간", "<gray>" + Mini.escape(darkforest.hours().status()), "<yellow>클릭하면 설정을 엽니다"), viewer -> settings.open(viewer, "world.yml", "server-hours")).needs(Access.SETTINGS));
        long next = darkforest.backups().untilNext();
        buttons.put(23, button(window.icon(player, Material.ENDER_CHEST, "backup", "<#bfe3ff>백업", "<gray>보관 중 <white>" + darkforest.backups().list().size() + "개", next < 0 ? "<red>자동 백업 꺼짐" : "<gray>다음 자동 백업: <white>" + GameService.format(next) + " 뒤",
                darkforest.backups().scheduled() == null ? "" : "<yellow>복원 예약됨"), viewer -> backups(viewer, 0)));
        buttons.put(20, button(window.icon(player, Material.WRITTEN_BOOK, "list", "<#bfe3ff>규칙", "<gray>설정으로 만든 게임 규칙을 보냅니다.", "<gray>Discord: " + (darkforest.auth() != null && darkforest.auth().botConnected() ? "<green>연결됨" : "<red>연결되지 않음")), this::rules));
        buttons.put(25, button(window.icon(player, Material.LIGHTNING_ROD, "reload", "<#bfe3ff>다시 읽기", "<gray>파일을 직접 고친 뒤 적용합니다."), this::reload).needs(Access.SETTINGS));
        buttons.put(10, new Button(window.icon(player, Material.NETHER_STAR, "info", "<white>서버 상태", "<gray>접속 중 <white>" + Bukkit.getOnlinePlayers().size() + "명", "<gray>운영 시간: <white>" + Mini.escape(darkforest.hours().status()),
                "<gray>팀 게임: " + (game != null && game.running() ? "<green>진행 중" : "<white>대기 중"), "<gray>서버 속도: <white>" + Math.round(darkforest.watch().tps() * 10) / 10d + " TPS"), click -> { }));
        window.buttons(player, "Darkforest 관리", buttons);
    }

    private void reload(Player player) {
        List<Button> entries = new ArrayList<>();
        List<String> targets = new ArrayList<>(List.of("all"));
        targets.addAll(reloads.names());
        for (String target : targets) {
            entries.add(button(window.icon(player, Material.LIGHTNING_ROD, "reload", "<white>" + target, target.equals("auth") ? "<yellow>Discord 봇이 다시 켜집니다." : "<gray>클릭하면 다시 읽습니다."), viewer -> Scheduler.runGlobal(darkforest.plugin(), () -> {
                String error = null;
                window.log(viewer, "설정 다시 읽기: " + target);
                try {
                    reloads.run(target);
                } catch (RuntimeException e) {
                    error = e.getMessage();
                }
                String failure = error;
                Scheduler.runEntity(darkforest.plugin(), viewer, () -> Reply.result(viewer, failure == null, failure == null ? "다시 읽었습니다: " + target : "다시 읽지 못했습니다: " + failure));
            })));
        }
        window.list(player, "다시 읽기", entries, 0, page -> { }, this::open, Map.of());
    }

    // ------------------------------------------------------------ 규칙
    private void rules(Player player) {
        List<Button> entries = new ArrayList<>();
        entries.add(button(window.icon(player, Material.WRITTEN_BOOK, "list", "<white>규칙 보기", "<gray>나에게만 보입니다."), viewer -> {
            viewer.closeInventory();
            darkforest.rules().index(viewer);
        }));
        entries.add(button(window.icon(player, Material.LIGHTNING_ROD, "reload", "<white>Discord에 보내기", "<gray>규칙 채널의 글을 지금 설정으로 고칩니다."), viewer -> {
            window.log(viewer, "규칙을 Discord에 보냄");
            darkforest.rules().publish().thenAccept(result -> Scheduler.runEntity(darkforest.plugin(), viewer, () -> Reply.result(viewer, result.ok(), result.message())));
        }).needs(Access.GAME));
        entries.add(button(window.icon(player, Material.PAPER, "text", "<white>게임에 보내기", "<gray>접속한 모든 사람에게 채팅으로 보냅니다."), viewer -> {
            viewer.closeInventory();
            window.log(viewer, "규칙을 게임에 보냄");
            darkforest.rules().broadcast();
        }).needs(Access.GAME));
        entries.add(button(window.icon(player, Material.COMPARATOR, "settings", "<white>규칙 설정"), viewer -> settings.open(viewer, "team.yml", "rules")).needs(Access.SETTINGS));
        window.list(player, "규칙", entries, 0, page -> { }, this::open, Map.of());
    }

    // ------------------------------------------------------------ 팀 게임
    private void game(Player player) {
        GameService game = darkforest.gameService();
        List<Button> entries = new ArrayList<>();
        if (game.running()) entries.add(button(window.icon(player, Material.BARRIER, "no", "<red>게임 끝내기", "<gray>승패를 정하지 않고 끝냅니다."), viewer -> window.confirm(viewer, "게임 끝내기", List.of("진행 중인 팀 게임을 끝냅니다.", "승리 가문은 정해지지 않습니다."), admin -> {
            var result = game.stop();
            Reply.result(admin, result.ok(), result.message());
            open(admin);
        }, this::game)).needs(Access.GAME));
        else entries.add(button(window.icon(player, Material.IRON_SWORD, "game", "<green>게임 시작", "<gray>가문을 산개하고 시작합니다."), viewer -> window.confirm(viewer, "게임 시작", List.of("구성원이 있는 가문을 모두 산개합니다.", "game.start.reset-previous 가 켜져 있으면", "지난 파일런과 창고를 지웁니다."), admin -> {
            admin.closeInventory();
            Reply.info(admin, "가문을 산개할 위치를 찾는 중입니다.");
            game.start().thenAccept(result -> Scheduler.runEntity(darkforest.plugin(), admin, () -> Reply.result(admin, result.ok(), result.message())));
        }, this::game)).needs(Access.GAME));
        if (game.running()) entries.add(button(window.icon(player, game.paused() ? Material.LIME_DYE : Material.ORANGE_DYE, "pause", game.paused() ? "<green>다시 시작" : "<#ffd98f>일시정지", "<gray>사망 제한과 제한 시간도 함께 멈춥니다."), viewer -> pause(viewer, this::game)).needs(Access.GAME));
        entries.add(button(window.icon(player, Material.GOLDEN_HELMET, "win", "<#ffd98f>지난 결과", "<gray>가장 최근에 끝난 게임의 순위"), viewer -> game.victory().open(viewer)));
        entries.add(button(window.icon(player, Material.COMPARATOR, "settings", "<white>승리 조건 설정"), viewer -> settings.open(viewer, "team.yml", "game", "victory")).needs(Access.SETTINGS));
        entries.add(button(window.icon(player, Material.COMPARATOR, "settings", "<white>팀 게임 설정"), viewer -> settings.open(viewer, "team.yml", "game")).needs(Access.SETTINGS));
        window.list(player, "팀 게임", entries, 0, page -> { }, this::open, Map.of());
    }

    private void pause(Player player, Consumer<Player> after) {
        GameService game = darkforest.gameService();
        if (game.paused()) {
            window.log(player, "게임 다시 시작");
            var result = game.resume();
            Reply.result(player, result.ok(), result.message());
            after.accept(player);
        } else if (!game.running()) Reply.fail(player, "진행 중인 게임이 없습니다.");
        else window.sign(player, List.of("", "^ 멈추는 이유", "비워도 됩니다", ""), lines -> {
            String reason = lines.getFirst().strip();
            window.log(player, "게임 일시정지" + (reason.isEmpty() ? "" : ": " + reason));
            var result = game.pause(reason);
            Reply.result(player, result.ok(), result.message());
            after.accept(player);
        });
    }

    // ------------------------------------------------------------ 점검 모드
    private void maintenance(Player player) {
        if (darkforest.maintenance().enabled()) window.confirm(player, "점검 끝내기", List.of("모두 다시 접속할 수 있게 합니다.", "점검하면서 멈춘 게임도 다시 시작합니다."), admin -> {
            darkforest.maintenance().set(false, "");
            open(admin);
        }, this::open);
        else window.sign(player, List.of("", "^ 점검 이유", "비워도 됩니다", ""), lines -> {
            String reason = lines.getFirst().strip();
            window.confirm(player, "점검 모드", List.of(reason.isEmpty() ? "이유 없음" : Mini.escape(reason), "관리자가 아닌 사람을 잠시 뒤 내보냅니다.", "진행 중인 게임을 함께 멈춥니다."), admin -> {
                darkforest.maintenance().set(true, reason);
                open(admin);
            }, this::open);
        });
    }

    // ------------------------------------------------------------ 플레이어 조사
    private void players(Player player, int page) {
        PlayerReport report = new PlayerReport(darkforest);
        List<Map.Entry<java.util.UUID, PlayerRecords.Info>> all = new ArrayList<>(darkforest.records().all());
        all.sort(java.util.Comparator.comparing((Map.Entry<java.util.UUID, PlayerRecords.Info> entry) -> Bukkit.getPlayer(entry.getKey()) == null).thenComparing(entry -> -entry.getValue().lastJoin()));
        List<Button> entries = new ArrayList<>();
        for (var entry : all) {
            PlayerRecords.Info info = entry.getValue();
            boolean online = Bukkit.getPlayer(entry.getKey()) != null;
            SnowItem head = window.icon(player, Material.PLAYER_HEAD, null, (online ? "<green>" : "<gray>") + Mini.escape(info.name()), online ? "<green>접속 중" : "<gray>마지막 접속: <white>" + PlayerReport.when(info.lastQuit()),
                    "<gray>처치 <white>" + info.gameKills() + " <gray>사망 <white>" + info.gameDeaths(), info.suspicions() > 0 ? "<red>의심 알림 " + info.suspicions() + "번" : "");
            entries.add(button(head.skullOwner(Bukkit.getOfflinePlayer(entry.getKey())), viewer -> person(viewer, report, entry.getKey(), page)));
        }
        window.list(player, "플레이어 조사", entries, page, next -> players(player, next), this::open, Map.of());
    }

    private void person(Player player, PlayerReport report, java.util.UUID id, int page) {
        List<Button> entries = new ArrayList<>();
        for (PlayerReport.Section section : report.of(id)) {
            Material icon = switch (section.title()) {
                case "기본" -> Material.PAPER;
                case "게임" -> Material.WHITE_BANNER;
                case "채굴" -> Material.DIAMOND_PICKAXE;
                default -> Material.IRON_SWORD;
            };
            entries.add(new Button(window.icon(player, icon, null, "<#bfe3ff>" + section.title(), section.lines().stream().map(line -> "<gray>" + Mini.escape(line.getKey()) + ": <white>" + Mini.escape(line.getValue())).toArray(String[]::new)), click -> { }));
        }
        Map<Integer, Button> extras = new HashMap<>();
        String name = report.name(id);
        Player target = Bukkit.getPlayer(id);
        if (target != null) extras.put(47, button(window.icon(player, Material.ENDER_PEARL, "teleport", "<white>이 사람에게 이동"), viewer -> {
            window.log(viewer, name + " 님에게 이동");
            Scheduler.runEntity(darkforest.plugin(), target, () -> {
                Location at = target.getLocation();
                Scheduler.runEntity(darkforest.plugin(), viewer, () -> teleport(viewer, at));
            });
        }).needs(Access.GAME));
        extras.put(49, button(window.icon(player, Material.WRITABLE_BOOK, "log", "<white>관련 관리자 기록"), viewer -> logs(viewer, name, 0)));
        if (darkforest.gameService() != null && darkforest.gameService().barred(id)) extras.put(51, button(window.icon(player, Material.LIME_CONCRETE, "yes", "<green>사망 제한 풀기"), viewer -> {
            window.log(viewer, "사망 제한 해제: " + name);
            darkforest.gameService().revive(id);
            person(viewer, report, id, page);
        }).needs(Access.GAME));
        window.list(player, Mini.escape(name), entries, 0, next -> { }, viewer -> players(viewer, page), extras);
    }

    // ------------------------------------------------------------ 관리자 기록
    private void logs(Player player, String filter, int page) {
        List<Button> entries = new ArrayList<>();
        for (AuditLog.Entry entry : darkforest.audit().recent(filter)) {
            Material icon = switch (entry.type()) {
                case COMMAND -> Material.COMMAND_BLOCK;
                case SCREEN -> Material.COMPARATOR;
                case DISCORD -> Material.BELL;
                case STORAGE -> Material.BARREL;
                case SUSPICION -> Material.SPYGLASS;
            };
            List<String> lines = new ArrayList<>(List.of("<gray>" + entry.clock()));
            for (int at = 0; at < entry.text().length() && lines.size() < 8; at += 45) lines.add("<white>" + Mini.escape(entry.text().substring(at, Math.min(entry.text().length(), at + 45))));
            entries.add(new Button(window.icon(player, icon, null, (entry.type() == AuditLog.Type.SUSPICION ? "<red>" : "<#bfe3ff>") + Mini.escape(entry.who()), lines.toArray(String[]::new)), click -> { }));
        }
        Map<Integer, Button> extras = new HashMap<>();
        extras.put(53, new Button(window.icon(player, Material.OAK_SIGN, "text", "<white>찾기", filter.isEmpty() ? "<gray>이름이나 내용으로 찾습니다." : "<aqua>" + Mini.escape(filter)), click -> window.input(click.player(), filter, "이름이나 내용", text -> logs(click.player(), text, 0))));
        window.list(player, filter.isEmpty() ? "관리자 기록" : "기록: " + Mini.escape(filter), entries, page, next -> logs(player, filter, next), this::open, extras);
    }

    // ------------------------------------------------------------ 가문
    /** 가문 작업은 파일과 Discord를 다루므로 비동기로 실행하고, 끝나면 결과를 알린 뒤 창을 다시 엶 */
    private void run(Player player, Supplier<FamilyService.Result> work, Consumer<Player> after) {
        Scheduler.runAsync(darkforest.plugin(), () -> {
            FamilyService.Result result = work.get();
            Scheduler.runEntity(darkforest.plugin(), player, () -> {
                Reply.result(player, result.ok(), result.message());
                after.accept(player);
            });
        });
    }

    private void families(Player player, int page) {
        FamilyService families = darkforest.familyService();
        List<Button> entries = new ArrayList<>();
        for (FamilyData family : families.store().all()) {
            entries.add(button(window.icon(player, Material.WHITE_BANNER, "family", "<#bfe3ff>" + Mini.escape(family.familyName()), "<gray>리더: <white>" + Mini.escape(family.leader() == null ? "없음" : family.leader()),
                    "<gray>인원: <white>" + family.participantCount() + "명 <gray>(접속 " + families.online(family).size() + "명)",
                    "<gray>파일런: <white>" + (darkforest.pylonService() == null ? 0 : darkforest.pylonService().of(family.familyName()).size()) + "개"), viewer -> family(viewer, family.familyName(), 0)));
        }
        Map<Integer, Button> extras = new HashMap<>();
        extras.put(53, new Button(window.icon(player, Material.EMERALD, "add", "<green>가문 만들기"), click -> window.sign(click.player(), List.of("", "^ 가문 이름", "", "^ 리더 (선택)"), lines -> {
            Player admin = click.player();
            String name = lines.getFirst().strip();
            String leader = lines.get(2).strip();
            if (name.isEmpty()) families(admin, page);
            else {
                window.log(admin, "가문 만들기: " + name + (leader.isEmpty() ? "" : ", 리더 " + leader));
                run(admin, () -> families.create(name, leader.isEmpty() ? null : leader), viewer -> families(viewer, page));
            }
        })).needs(Access.GAME));
        window.list(player, "가문", entries, page, next -> families(player, next), this::open, extras);
    }

    private void family(Player player, String name, int page) {
        FamilyService families = darkforest.familyService();
        FamilyData family = families.store().byName(name);
        if (family == null) {
            families(player, 0);
            return;
        }
        Consumer<Player> again = viewer -> family(viewer, name, page);
        List<Button> entries = new ArrayList<>();
        for (String member : family.participants()) {
            boolean leader = family.isLeader(member);
            Identity identity = families.identity(member);
            boolean online = identity != null && Bukkit.getPlayer(identity.uniqueId()) != null;
            SnowItem head = window.icon(player, Material.PLAYER_HEAD, null, (leader ? "<gold>★ " : "<white>") + Mini.escape(member), online ? "<green>접속 중" : "<gray>접속 종료", leader ? "<gold>리더" : "<yellow>좌클릭 추방, Shift+클릭 리더로 지정");
            if (identity != null) head.skullOwner(Bukkit.getOfflinePlayer(identity.uniqueId()));
            entries.add(new Button(head, click -> {
                if (leader) return;
                boolean promote = click.isShift();
                window.later(click.player(), viewer -> window.confirm(viewer, promote ? "리더 바꾸기" : "구성원 추방", List.of("<white>" + Mini.escape(member), promote ? "지금 리더는 구성원이 됩니다." : "이 가문에서 추방합니다."), admin -> run(admin, () -> {
                    if (!promote) return families.removeMember(name, member);
                    FamilyData current = families.store().byName(name);
                    if (current != null && current.leader() != null) {
                        FamilyService.Result demoted = families.addMember(name, current.leader()); // 리더를 넣으면 구성원으로 강등
                        if (!demoted.ok()) return demoted;
                    }
                    return families.setLeader(name, member);
                }, again), again));
            }).needs(leader ? Access.VIEW : Access.GAME));
        }
        Map<Integer, Button> extras = new HashMap<>();
        extras.put(46, new Button(window.icon(player, Material.EMERALD, "add", "<green>구성원 추가"), click -> window.input(click.player(), "", "등록 이름", text -> {
            if (text.isEmpty()) again.accept(click.player());
            else {
                window.log(click.player(), name + " 가문에 구성원 추가: " + text);
                run(click.player(), () -> families.addMember(name, text), again);
            }
        })).needs(Access.GAME));
        extras.put(47, new Button(window.icon(player, Material.NAME_TAG, "text", "<white>접두사", "<aqua>" + Mini.escape(family.prefix())), click -> window.sign(click.player(), SignText.lines(family.prefix()), lines -> {
            window.log(click.player(), name + " 가문의 접두사: " + String.join("", lines));
            run(click.player(), () -> families.setPrefix(name, String.join("", lines)), again);
        })).needs(Access.GAME));
        if (darkforest.pylonService() != null) extras.put(50, button(window.icon(player, Material.CHEST, "folder", "<white>선물보관함", "<gray>개수를 보고 고칩니다."), viewer -> gifts(viewer, name)));
        extras.put(49, new Button(window.icon(player, Material.CLOCK, "number", "<white>최대 인원", "<aqua>" + (families.maxMembers(family) == 0 ? "무제한" : families.maxMembers(family) + "명"), "<gray>0: 무제한"), click -> window.input(click.player(), String.valueOf(families.configuredMaxMembers(family)), "최대 인원", text -> {
            if (text.matches("\\d{1,4}")) {
                window.log(click.player(), name + " 가문의 최대 인원: " + text);
                run(click.player(), () -> families.setMaxMembers(name, Integer.parseInt(text)), again);
            }
            else {
                Reply.fail(click.player(), "0 이상의 정수를 입력하세요.");
                again.accept(click.player());
            }
        })).needs(Access.GAME));
        if (family.spawn() != null && family.spawn().location() != null) extras.put(51, button(window.icon(player, Material.ENDER_PEARL, "teleport", "<white>시작 위치로 이동"), viewer -> teleport(viewer, family.spawn().location())).needs(Access.GAME));
        extras.put(53, button(window.icon(player, Material.RED_CONCRETE, "no", "<red>가문 삭제"), viewer -> window.confirm(viewer, "가문 삭제", List.of("<white>" + Mini.escape(name), "구성원의 소속과 파일런, 창고가 함께 사라집니다.", "창고의 아이템은 그 자리에 떨어집니다."),
                admin -> run(admin, () -> families.remove(name), next -> families(next, 0)), again)).needs(Access.GAME));
        window.list(player, Mini.escape(name), entries, page, next -> family(player, name, next), viewer -> families(viewer, 0), extras);
    }

    private void gifts(Player player, String family) {
        List<Button> entries = new ArrayList<>();
        var pylons = darkforest.pylonService();
        for (String id : pylons.gifts().ids()) {
            int amount = pylons.gifts().amount(family, id);
            entries.add(new Button(window.icon(player, Material.CHEST, "number", "<white>" + Mini.escape(id), "<aqua>" + amount + "개", "<yellow>클릭하면 고칩니다"), click -> window.input(click.player(), String.valueOf(amount), "개수", text -> {
                if (!text.matches("\\d{1,7}")) Reply.fail(click.player(), "0 이상의 정수를 입력하세요.");
                else if (Integer.parseInt(text) != amount) {
                    window.log(click.player(), family + " 가문의 선물보관함 " + id + ": " + amount + " → " + text);
                    pylons.setGift(family, id, Integer.parseInt(text));
                }
                gifts(click.player(), family);
            })).needs(Access.GAME));
        }
        window.list(player, "선물보관함", entries, 0, page -> { }, viewer -> family(viewer, family, 0), Map.of());
    }

    private void teleport(Player player, Location location) {
        player.closeInventory();
        Scheduler.teleport(darkforest.plugin(), player, location);
    }

    // ------------------------------------------------------------ 파일런
    private void pylons(Player player, int page) {
        List<Button> entries = new ArrayList<>();
        for (PylonData pylon : darkforest.pylonService().all()) {
            Location at = pylon.location();
            entries.add(new Button(window.icon(player, pylon.active() ? Material.BEACON : Material.GRAY_DYE, null, "<#7fe0c8>" + Mini.escape(pylon.family()), at == null ? "<red>월드를 찾을 수 없음" : "<gray>" + at.getWorld().getName() + " <white>" + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ(),
                    pylon.active() ? "<green>활성화됨" : "<red>비활성화됨", "<yellow>좌클릭 이동, 우클릭 창고 열기, Q 제거"), click -> {
                if (click.isRight()) window.later(click.player(), viewer -> darkforest.storageAudit().open(viewer, pylon));
                else if (click.type() == ClickType.DROP) window.later(click.player(), viewer -> window.confirm(viewer, "파일런 제거", List.of("<white>" + Mini.escape(pylon.family()), "합병 없이 제거합니다.", "창고의 아이템은 그 자리에 떨어집니다."), admin -> {
                    darkforest.pylonService().remove(pylon);
                    pylons(admin, page);
                }, admin -> pylons(admin, page)));
                else if (at != null) window.later(click.player(), viewer -> teleport(viewer, at.clone().add(1.5, 1, 0.5)));
            }).needs(Access.GAME));
        }
        for (PylonData decoy : darkforest.pylonService().decoys().all()) {
            Location at = decoy.location();
            entries.add(new Button(window.icon(player, Material.SCULK_CATALYST, null, "<#b7a0d8>" + Mini.escape(decoy.family()) + " <gray>(미끼)", at == null ? "<red>월드를 찾을 수 없음" : "<gray>" + at.getWorld().getName() + " <white>" + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ(),
                    "<yellow>좌클릭 이동, Q 제거"), click -> {
                if (click.type() == ClickType.DROP) window.later(click.player(), viewer -> window.confirm(viewer, "미끼 파일런 제거", List.of("<white>" + Mini.escape(decoy.family())), admin -> {
                    darkforest.pylonService().decoys().remove(decoy);
                    pylons(admin, page);
                }, admin -> pylons(admin, page)));
                else if (at != null) window.later(click.player(), viewer -> teleport(viewer, at.clone().add(1.5, 1, 0.5)));
            }).needs(Access.GAME));
        }
        Map<Integer, Button> extras = new HashMap<>();
        extras.put(53, button(window.icon(player, Material.COMPARATOR, "settings", "<white>파일런 설정"), viewer -> settings.open(viewer, "pylon.yml", "pylon")).needs(Access.SETTINGS));
        window.list(player, "파일런", entries, page, next -> pylons(player, next), this::open, extras);
    }

    // ------------------------------------------------------------ 사망 제한
    private void deaths(Player player, int page) {
        List<Button> entries = new ArrayList<>();
        for (GameService.Banned banned : darkforest.gameService().banned()) {
            SnowItem head = window.icon(player, Material.PLAYER_HEAD, null, "<red>" + Mini.escape(banned.name()), darkforest.gameService().waitingForPylon(banned.id()) ? "<gray>가문의 파일런을 기다리는 중" : "<gray>남은 시간: <white>" + GameService.format(banned.remaining()), "<gray>죽은 횟수: <white>" + banned.deaths() + "회", "<yellow>클릭하면 비용 없이 풉니다");
            entries.add(button(head.skullOwner(Bukkit.getOfflinePlayer(banned.id())), viewer -> {
                window.log(viewer, "사망 제한 해제: " + banned.name());
                boolean done = darkforest.gameService().revive(banned.id());
                Reply.result(viewer, done, done ? banned.name() + " 님의 접속 제한을 풀었습니다." : "이미 제한이 끝났습니다.");
                deaths(viewer, page);
            }).needs(Access.GAME));
        }
        window.list(player, "사망 제한", entries, page, next -> deaths(player, next), this::open, Map.of());
    }

    // ------------------------------------------------------------ 백업
    private void backups(Player player, int page) {
        BackupService backups = darkforest.backups();
        String scheduled = backups.scheduled();
        Consumer<Player> again = viewer -> backups(viewer, page);
        List<Button> entries = new ArrayList<>();
        for (BackupArchive.Entry entry : backups.list()) {
            String kind = switch (entry.kind()) {
                case "auto" -> "자동";
                case "game" -> "게임 시작·종료";
                case "restore" -> "복원하기 직전";
                default -> "직접 만듦";
            };
            entries.add(new Button(window.icon(player, Material.ENDER_CHEST, "backup", (entry.name().equals(scheduled) ? "<yellow>▶ " : "<white>") + entry.time().format(TIME), "<gray>" + kind + ", " + Math.max(1, entry.size() / 1024) + "KB", entry.name().equals(scheduled) ? "<yellow>복원 예약됨" : "",
                    "<yellow>좌클릭 게임 데이터 복원", "<yellow>Shift+좌클릭 설정 파일까지 복원", "<yellow>우클릭 가문 하나만 되돌리기", "<yellow>Q 지우기"), click -> {
                if (click.isRight()) {
                    window.later(click.player(), viewer -> restoreFamily(viewer, entry.name(), page));
                    return;
                }
                boolean delete = click.type() == ClickType.DROP;
                boolean all = click.isShift();
                window.later(click.player(), viewer -> window.confirm(viewer, delete ? "백업 지우기" : "백업 복원", delete ? List.of("<white>" + entry.name(), "지운 백업은 되돌릴 수 없습니다.")
                        : List.of("<white>" + entry.name(), all ? "게임 데이터와 설정 파일을 되돌립니다." : "게임 데이터만 되돌립니다.", "서버를 껐다 켤 때 적용됩니다.", "월드와 인벤토리는 바뀌지 않습니다."), admin -> {
                    try {
                        if (delete) Reply.result(admin, backups.archive().delete(entry.name()), entry.name() + " 지우기");
                        else {
                            backups.schedule(entry.name(), all);
                            Reply.ok(admin, "복원을 예약했습니다. 서버를 껐다 켜면 적용됩니다.");
                        }
                    } catch (IOException e) {
                        Reply.fail(admin, e.getMessage());
                    }
                    again.accept(admin);
                }, again));
            }).needs(Access.SETTINGS));
        }
        Map<Integer, Button> extras = new HashMap<>();
        extras.put(53, button(window.icon(player, Material.EMERALD, "add", "<green>지금 백업"), viewer -> {
            window.log(viewer, "백업 만들기");
            backups.create(BackupService.Kind.MANUAL).whenComplete((entry, error) -> Scheduler.runEntity(darkforest.plugin(), viewer, () -> {
                Reply.result(viewer, error == null, error == null ? "백업을 만들었습니다: " + entry.name() : "백업을 만들지 못했습니다: " + error.getMessage());
                backups(viewer, 0);
            }));
        }).needs(Access.GAME));
        extras.put(52, button(window.icon(player, Material.COMPARATOR, "settings", "<white>백업 설정"), viewer -> settings.open(viewer, "config.yml", "backup")).needs(Access.SETTINGS));
        if (scheduled != null) extras.put(47, button(window.icon(player, Material.RED_CONCRETE, "no", "<red>복원 예약 취소", "<gray>" + scheduled), viewer -> {
            try {
                backups.cancel();
            } catch (IOException e) {
                Reply.fail(viewer, e.getMessage());
            }
            window.log(viewer, "복원 예약 취소");
            again.accept(viewer);
        }).needs(Access.SETTINGS));
        window.list(player, "백업", entries, page, next -> backups(player, next), this::open, extras);
    }

    private void restoreFamily(Player player, String backup, int page) {
        List<String> names;
        try {
            names = darkforest.familyRestore().families(backup);
        } catch (IOException e) {
            Reply.fail(player, e.getMessage());
            return;
        }
        Consumer<Player> again = viewer -> restoreFamily(viewer, backup, page);
        List<Button> entries = new ArrayList<>();
        for (String name : names) entries.add(new Button(window.icon(player, Material.WHITE_BANNER, "family", "<#bfe3ff>" + Mini.escape(name), "<yellow>좌클릭 창고 내용만", "<yellow>Shift+좌클릭 구성원, 파일런, 선물까지"), click -> {
            boolean all = click.isShift();
            window.later(click.player(), viewer -> window.confirm(viewer, "가문 되돌리기", List.of("<white>" + Mini.escape(name) + "</white> (" + backup + (all ? ", 전부" : ", 창고만") + ")", all ? "다른 가문의 구성원이 된 사람도 데려옵니다." : "지금 있는 파일런의 창고만 바꿉니다.",
                    "그 뒤에 꺼내 간 아이템은 회수되지 않으므로", "아이템이 늘어날 수 있습니다.", "지금 상태는 먼저 백업합니다."), admin -> darkforest.familyRestore().restore(backup, name, all).whenComplete((result, error) -> Scheduler.runEntity(darkforest.plugin(), admin, () -> {
                Reply.result(admin, error == null && result.ok(), error == null ? result.message() : "되돌리지 못했습니다: " + error.getMessage());
                again.accept(admin);
            })), again));
        }).needs(Access.SETTINGS));
        window.list(player, "가문 되돌리기", entries, 0, next -> { }, viewer -> backups(viewer, page), Map.of());
    }
}
