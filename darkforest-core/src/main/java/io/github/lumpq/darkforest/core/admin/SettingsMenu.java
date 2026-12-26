package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.admin.AdminWindow.Button;
import io.github.lumpq.darkforest.core.command.Reloads;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.gui.GuiClick;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;

/** yml 파일의 모든 값을 창에서 보고 바꿉니다. 설명은 파일의 주석을 그대로 보여 줍니다. */
final class SettingsMenu {
    private record Source(String file, String title, Material material, String description) {}

    private static final List<Source> FILES = List.of(
            new Source("config.yml", "기본 설정", Material.COMPARATOR, "기능 on/off, 텍스처, 소리, 자동 백업, 관리자 기록과 알림, 점검"),
            new Source("world.yml", "월드", Material.GRASS_BLOCK, "월드 경계, 운영 시간, 게임룰, 금지 아이템, 네더, 엔드"),
            new Source("players.yml", "플레이어", Material.PLAYER_HEAD, "Discord 인증, 유저 평가, 접속 종료 아바타"),
            new Source("team.yml", "가문과 팀 게임", Material.WHITE_BANNER, "가문, 산개, 승리 조건, 사망 제한, 채팅"),
            new Source("pylon.yml", "파일런", Material.BEACON, "파일런 규칙, 창고, 메뉴, 상점"),
            new Source("items.yml", "아이템과 비용", Material.CHEST, "커스텀 아이템, 강화석·마법가루 얻기, 장비 그룹, 비용"),
            new Source("runes.yml", "룬", Material.AMETHYST_CLUSTER, "룬의 등급과 속성별 효과, 얻는 곳, 강화와 각인 창"),
            new Source("enhance.yml", "강화", Material.ANVIL, "단계와 확률, 표시, 강화 창, 메시지"),
            new Source("abilities.yml", "능력", Material.BLAZE_POWDER, "강화 능력치와 특수 능력"),
            new Source("enchant.yml", "랜덤 인챈트", Material.ENCHANTING_TABLE, "후보, 슬롯, 저주, 고정, 창, 메시지"));

    /** 새 항목을 만들 때 채워 넣을 내용. 파일과 위치 → 값 */
    private static final Map<String, Map<String, Object>> TEMPLATES = Map.of(
            "pylon.yml:pylon-menu/main/custom", Map.of("enabled", true, "leader-only", false, "slot", 31, "close", true, "material", "BOOK", "name", "<yellow>새 버튼", "lore", List.of(), "commands", List.of()),
            "pylon.yml:pylon-menu/shop/offers", Map.of("enabled", true, "slot", 22, "levels", 10, "material", "STONE", "name", "<yellow>새 품목", "lore", List.of("<gray>비용: <green><levels>레벨"),
                    "rewards", List.of(Map.of("material", "STONE", "amount", 1))),
            "pylon.yml:pylon/upgrade/tree", Map.of("slot", 53, "material", "NETHER_STAR", "name", "<white>새 강화", "lore", List.of(), "requires", List.of(), "cost", List.of(Map.of("material", "DIAMOND", "amount", 16)), "effects", Map.of("zone-size", 10)),
            "runes.yml:runes/loot/structures", Map.of("tables", List.of("chests/simple_dungeon"), "chances", Map.of("common", 5.0)),
            "items.yml:custom", Map.of("material", "PAPER", "name", "<white>새 아이템", "lore", List.of(), "glow", false, "match", List.of("marker")));

    private record View(String file, List<Object> path, int page) {
        View at(int page) { return new View(file, path, page); }
        View child(Object key) {
            List<Object> next = new ArrayList<>(path);
            next.add(key);
            return new View(file, List.copyOf(next), 0);
        }
        View parent() { return new View(file, path.subList(0, path.size() - 1), 0); }
        String location() { return String.join("/", path.stream().map(String::valueOf).toList()); }
        String last() { return path.getLast() instanceof Integer index ? (index + 1) + "번째" : String.valueOf(path.getLast()); }
    }

    private final DarkforestImpl darkforest;
    private final AdminWindow window;
    private final Reloads reloads;
    private final SettingsCommand settings;
    private final ConfigEditor editor;
    private final Consumer<Player> home;

    SettingsMenu(DarkforestImpl darkforest, AdminWindow window, Reloads reloads, SettingsCommand settings, Consumer<Player> home) {
        this.darkforest = darkforest;
        this.window = window;
        this.reloads = reloads;
        this.settings = settings;
        this.home = home;
        this.editor = new ConfigEditor(darkforest.plugin().getDataFolder().toPath(), darkforest.plugin()::getResource);
    }

    // ------------------------------------------------------------ 파일 목록
    void open(Player player) {
        List<Button> entries = new ArrayList<>();
        for (Source source : FILES) {
            entries.add(new Button(window.icon(player, source.material(), "folder", "<#bfe3ff>" + source.title(), "<dark_gray>" + source.file(), "<gray>" + source.description()),
                    click -> window.later(click.player(), viewer -> open(viewer, new View(source.file(), List.of(), 0)))));
        }
        window.list(player, "설정", entries, 0, page -> { }, home, Map.of());
    }

    /** 다른 화면에서 특정 위치를 바로 엶 */
    void open(Player player, String file, String... path) { open(player, new View(file, List.of((Object[]) path), 0)); }

    // ------------------------------------------------------------ 항목 목록
    private void open(Player player, View view) {
        ConfigEditor.Doc doc;
        try {
            doc = editor.load(view.file());
        } catch (IOException e) {
            Reply.fail(player, e.getMessage());
            return;
        }
        Object current = doc.value(view.path());
        if (!view.path().isEmpty() && !container(current)) { // 그사이 지워졌으면 위로
            open(player, view.parent());
            return;
        }
        List<Button> entries = new ArrayList<>();
        for (Object key : doc.children(view.path())) entries.add(entry(player, doc, view, view.child(key)));

        Map<Integer, Button> extras = new HashMap<>();
        boolean list = current instanceof List<?>;
        extras.put(49, new Button(window.icon(player, Material.OAK_SIGN, "info", "<white>" + Mini.escape(view.file()), lore(doc, view, "<gray>위치: <white>" + (view.path().isEmpty() ? "최상위" : Mini.escape(view.location())), "",
                "<yellow>좌클릭 <gray>열기, 바꾸기", "<yellow>우클릭 <gray>숫자 +1, 재료는 손에 든 아이템", "<yellow>Shift+우클릭 <gray>숫자 -1", "<yellow>Q <gray>기본값으로 되돌리기, 목록에서 지우기", "<yellow>F <gray>복제하기")), click -> { }));
        if (!view.path().isEmpty()) extras.put(53, new Button(window.icon(player, Material.EMERALD, "add", "<green>추가", list ? "<gray>목록 끝에 새 값을 넣습니다." : "<gray>새 항목을 만듭니다."), click -> add(click.player(), doc, view, list)));
        String title = view.path().isEmpty() ? view.file() : SignText.lines(view.last()).getFirst();
        window.list(player, Mini.escape(title), entries, view.page(), page -> open(player, view.at(page)),
                viewer -> { if (view.path().isEmpty()) open(viewer); else open(viewer, view.parent()); }, extras);
    }

    private static boolean container(Object value) {
        return value instanceof org.bukkit.configuration.ConfigurationSection || value instanceof Map<?, ?> || value instanceof List<?>;
    }

    private static boolean secret(View view) { return !view.path().isEmpty() && view.path().getLast() instanceof String key && key.toLowerCase(java.util.Locale.ROOT).contains("token"); }

    private String[] lore(ConfigEditor.Doc doc, View view, String... lines) {
        List<String> out = new ArrayList<>(List.of(lines));
        List<String> comments = doc.comments(view.path());
        if (!comments.isEmpty()) out.add(0, "");
        int at = 0;
        for (String comment : comments.stream().limit(6).toList()) out.add(at++, "<#8fb4d0>" + Mini.escape(comment.length() > 70 ? comment.substring(0, 70) + "…" : comment));
        return out.toArray(String[]::new);
    }

    /** 목록 안의 묶음은 순서만으로 알아보기 어려우므로 대표 값을 함께 보여 줌 */
    private static String name(ConfigEditor.Doc doc, View view) {
        if (!(view.path().getLast() instanceof Integer)) return view.last();
        Object value = doc.value(view.path());
        if (value instanceof Map<?, ?> map) for (String key : List.of("type", "item", "material", "name", "id")) if (map.get(key) != null) return view.last() + " (" + map.get(key) + ")";
        return view.last();
    }

    private Button entry(Player player, ConfigEditor.Doc doc, View view, View child) {
        Object value = doc.value(child.path());
        String title = Mini.escape(name(doc, child));
        String origin = doc.isDefault(child.path()) ? "<dark_gray>기본값 사용 중" : "";
        if (container(value)) {
            boolean list = value instanceof List<?>;
            int size = doc.children(child.path()).size();
            return new Button(window.icon(player, list ? Material.BOOKSHELF : Material.CHEST_MINECART, list ? "list" : "folder", "<#ffd98f>" + title, lore(doc, child, "<gray>" + (list ? "목록 " : "항목 ") + size + "개", origin)), click -> {
                if (manage(click, doc, view, child)) return;
                window.later(click.player(), viewer -> open(viewer, child));
            });
        }
        if (value instanceof Boolean on) {
            return new Button(window.icon(player, on ? Material.LIME_DYE : Material.GRAY_DYE, on ? "on" : "off", "<white>" + title, lore(doc, child, on ? "<green>켜짐" : "<red>꺼짐", origin, "<yellow>클릭하면 바꿉니다")), click -> {
                if (!manage(click, doc, view, child)) change(click.player(), view, child, !on);
            });
        }
        if (value instanceof Number number) {
            return new Button(window.icon(player, Material.CLOCK, "number", "<white>" + title, lore(doc, child, "<aqua>" + number, origin, "<yellow>좌클릭 입력, 우클릭 +, Shift+우클릭 −")), click -> {
                if (manage(click, doc, view, child)) return;
                if (click.isRight()) change(click.player(), view, child, step(number, click.isShift() ? -1 : 1));
                else window.input(click.player(), plain(number), child.last(), text -> changeText(click.player(), doc, view, child, text));
            });
        }
        String text = value == null ? "" : String.valueOf(value);
        String shown = secret(child) ? (text.isEmpty() ? "" : "••••••••") : SignText.encode(text);
        List<String> choices = choices(child);
        String[] lines = lore(doc, child, shown.isEmpty() ? "<dark_gray>(비어 있음)" : "<aqua>" + Mini.escape(shown.length() > 90 ? shown.substring(0, 90) + "…" : shown), origin,
                choices.isEmpty() ? "<yellow>좌클릭 입력" : "<yellow>클릭하면 다음 값으로 <gray>(" + String.join(", ", choices) + ")");
        Material icon = material(child) && Material.matchMaterial(text) instanceof Material found && found.isItem() && !found.isAir() ? found : Material.NAME_TAG;
        return new Button(window.icon(player, icon, icon == Material.NAME_TAG ? "text" : null, "<white>" + title, lines), click -> {
            if (manage(click, doc, view, child)) return;
            Player admin = click.player();
            if (!choices.isEmpty()) change(admin, view, child, choices.get((choices.indexOf(text) + 1) % choices.size()));
            else if (click.isRight() && material(child)) {
                Material held = admin.getInventory().getItemInMainHand().getType();
                if (held.isAir()) Reply.fail(admin, "손에 아이템을 들고 우클릭하세요.");
                else change(admin, view, child, held.name());
            } else editText(admin, secret(child) ? "" : text, edited -> changeText(admin, doc, view, child, edited), viewer -> open(viewer, view));
        });
    }

    // ------------------------------------------------------------ 되돌리기, 지우기, 복제
    /** @return Q나 F를 눌러 처리했으면 true */
    private boolean manage(GuiClick click, ConfigEditor.Doc doc, View view, View child) {
        Player player = click.player();
        if (click.type() == ClickType.DROP || click.type() == ClickType.CONTROL_DROP) {
            boolean element = child.path().getLast() instanceof Integer;
            if (!element && doc.isDefault(child.path())) {
                Reply.info(player, "이미 기본값입니다.");
                return true;
            }
            boolean removed = element || doc.defaultValue(child.path()) == null;
            window.later(player, viewer -> window.confirm(viewer, removed ? "항목 지우기" : "기본값으로 되돌리기", List.of("<white>" + Mini.escape(child.location()), removed ? "지운 내용은 되돌릴 수 없습니다." : "기본 파일의 값으로 바뀝니다."),
                    admin -> apply(admin, view, child, target -> target.remove(child.path()), removed ? "지웠습니다" : "기본값으로 되돌렸습니다"), admin -> open(admin, view)));
            return true;
        }
        if (click.type() != ClickType.SWAP_OFFHAND) return false;
        Object value = ConfigEditor.copy(doc.value(child.path()));
        if (child.path().getLast() instanceof Integer) {
            View added = view.child(doc.children(view.path()).size());
            apply(player, view, added, target -> target.set(added.path(), value), "복제했습니다");
        } else window.input(player, "", "새 항목 이름", name -> named(player, doc, view, name, added -> apply(player, view, added, target -> target.set(added.path(), value), "복제했습니다")));
        return true;
    }

    private void named(Player player, ConfigEditor.Doc doc, View view, String name, Consumer<View> action) {
        if (!name.matches("[\\p{L}\\p{N}_*-]{1,40}")) {
            if (!name.isEmpty()) Reply.fail(player, "이름은 글자, 숫자, -, _ 만 사용할 수 있습니다.");
            open(player, view);
        } else if (doc.children(view.path()).stream().anyMatch(key -> String.valueOf(key).equalsIgnoreCase(name))) {
            Reply.fail(player, "이미 있는 이름입니다: " + name);
            open(player, view);
        } else action.accept(view.child(name));
    }

    private void add(Player player, ConfigEditor.Doc doc, View view, boolean list) {
        List<Object> children = doc.children(view.path());
        if (list) {
            View added = view.child(children.size());
            Object sample = children.isEmpty() ? null : doc.value(view.child(children.getLast()).path());
            if (container(sample)) apply(player, view, added, target -> target.set(added.path(), ConfigEditor.copy(sample)), "마지막 항목을 복제해 추가했습니다");
            else editText(player, "", text -> { if (text.isEmpty()) open(player, view); else convert(player, view, added, sample, text); }, viewer -> open(viewer, view));
            return;
        }
        Map<String, Object> template = TEMPLATES.get(view.file() + ":" + view.location());
        window.sign(player, List.of("", "^ 이름", "", template == null ? "^ 값" : "셋째 줄은 비움"), lines -> named(player, doc, view, lines.getFirst().strip(), added -> {
            if (template != null) apply(player, view, added, target -> target.set(added.path(), new LinkedHashMap<>(template)), "추가했습니다");
            else {
                Object sample = children.isEmpty() ? null : doc.value(view.child(children.getFirst()).path());
                String text = lines.get(2).strip();
                if (container(sample)) apply(player, view, added, target -> target.set(added.path(), ConfigEditor.copy(sample)), "첫 항목을 복제해 추가했습니다");
                else convert(player, view, added, sample, text);
            }
        }));
    }

    // ------------------------------------------------------------ 값 입력과 검사
    /** 표지판 하나에 들어가면 바로, 길면 조각을 나눠 고치는 창을 엶 */
    private void editText(Player player, String text, Consumer<String> done, Consumer<Player> cancel) {
        List<String> parts = SignText.parts(SignText.encode(text));
        if (parts.size() > 1) {
            editParts(player, new ArrayList<>(parts), done, cancel);
            return;
        }
        window.sign(player, SignText.lines(SignText.encode(text)), lines -> done.accept(SignText.decode(String.join("", lines))));
    }

    private void editParts(Player player, List<String> parts, Consumer<String> done, Consumer<Player> cancel) {
        List<Button> entries = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            int index = i;
            entries.add(new Button(window.icon(player, Material.PAPER, "text", "<white>" + (i + 1) + "번째 조각", "<aqua>" + Mini.escape(parts.get(i)), "", "<yellow>좌클릭 고치기, Q 지우기"), click -> {
                if (click.type() == ClickType.DROP) {
                    parts.remove(index);
                    window.later(click.player(), viewer -> editParts(viewer, parts, done, cancel));
                } else editPart(click.player(), parts, index, done, cancel);
            }));
        }
        Map<Integer, Button> extras = new HashMap<>();
        extras.put(49, new Button(window.icon(player, Material.WRITABLE_BOOK, "info", "<white>전체 글", SignText.parts(String.join("", parts)).stream().map(part -> "<gray>" + Mini.escape(part)).toArray(String[]::new)), click -> { }));
        extras.put(52, new Button(window.icon(player, Material.EMERALD, "add", "<green>끝에 이어 쓰기"), click -> {
            parts.add("");
            editPart(click.player(), parts, parts.size() - 1, done, cancel);
        }));
        extras.put(53, new Button(window.icon(player, Material.LIME_CONCRETE, "yes", "<green>저장"), click -> window.later(click.player(), viewer -> done.accept(SignText.decode(String.join("", parts))))));
        window.list(player, "긴 글 고치기", entries, 0, page -> { }, cancel, extras);
    }

    private void editPart(Player player, List<String> parts, int index, Consumer<String> done, Consumer<Player> cancel) {
        window.sign(player, SignText.lines(parts.get(index)), lines -> {
            parts.set(index, String.join("", lines));
            parts.removeIf(String::isEmpty);
            editParts(player, parts, done, cancel);
        });
    }

    private void changeText(Player player, ConfigEditor.Doc doc, View view, View child, String text) {
        Object before = doc.value(child.path());
        if (text.equals(before instanceof Number number ? plain(number) : before) || secret(child) && text.isEmpty()) { // 그대로 닫음
            open(player, view);
            return;
        }
        Object sample = doc.defaultValue(child.path());
        convert(player, view, child, sample == null || before instanceof Double ? before : sample, text);
    }

    /** @param sample 같은 자리에 있던 값. 형식을 맞추는 데 사용 */
    private void convert(Player player, View view, View child, Object sample, String text) {
        try {
            Object known = child.path().stream().allMatch(String.class::isInstance) ? settings.check(child.file(), String.join(".", child.path().stream().map(String::valueOf).toList()), text) : null;
            Object value = known != null ? known : switch (sample) {
                case Integer ignored -> (Object) Integer.parseInt(text.strip());
                case Long ignored -> Long.parseLong(text.strip());
                case Number ignored -> finite(Double.parseDouble(text.strip()));
                case Boolean ignored -> {
                    if (!text.strip().matches("(?i)true|false")) throw new IllegalArgumentException("true 또는 false 를 입력하세요.");
                    yield Boolean.parseBoolean(text.strip());
                }
                case null, default -> text;
            };
            if (known == null && material(child)) {
                Material found = Material.matchMaterial(text.strip());
                if (found == null || !found.isItem() || found.isAir()) throw new IllegalArgumentException("사용할 수 없는 아이템입니다: " + text);
                value = found.name();
            }
            change(player, view, child, value);
        } catch (NumberFormatException e) {
            Reply.fail(player, (sample instanceof Integer ? "정수를" : "숫자를") + " 입력하세요: " + text);
            open(player, view);
        } catch (IllegalArgumentException e) {
            Reply.fail(player, e.getMessage());
            open(player, view);
        }
    }

    private static double finite(double value) {
        if (!Double.isFinite(value)) throw new NumberFormatException();
        return value;
    }

    private static boolean material(View view) { return !view.path().isEmpty() && view.path().getLast() instanceof String key && (key.equals("material") || key.endsWith("-material")); }

    private List<String> choices(View view) {
        return view.path().stream().allMatch(String.class::isInstance) ? settings.choices(view.file(), String.join(".", view.path().stream().map(String::valueOf).toList())) : List.of();
    }

    private static String plain(Number number) {
        double value = number.doubleValue();
        return value == Math.rint(value) && Math.abs(value) < 1e15 ? String.valueOf((long) value) : String.valueOf(number);
    }

    private static Number step(Number number, int direction) {
        if (number instanceof Integer value) return Math.addExact(value, direction);
        if (number instanceof Long value) return value + direction;
        double value = number.doubleValue();
        return Math.round((value + direction * (Math.abs(value) < 10 ? 0.1 : 1)) * 10000) / 10000d;
    }

    // ------------------------------------------------------------ 저장
    private void change(Player player, View view, View child, Object value) {
        try {
            Object checked = value;
            if (value instanceof Number number && child.path().stream().allMatch(String.class::isInstance)) { // +, - 로 범위를 벗어나는 경우
                Object known = settings.check(child.file(), String.join(".", child.path().stream().map(String::valueOf).toList()), String.valueOf(number));
                if (known != null) checked = known;
            }
            Object saved = checked;
            apply(player, view, child, doc -> doc.set(child.path(), saved), secret(child) ? "저장했습니다" : "→ " + SignText.encode(String.valueOf(saved)));
        } catch (IllegalArgumentException | ArithmeticException e) {
            Reply.fail(player, e.getMessage());
            window.later(player, viewer -> open(viewer, view));
        }
    }

    private static String brief(Object value) {
        String text = value == null ? "없음" : value instanceof org.bukkit.configuration.ConfigurationSection section ? "항목 " + section.getKeys(false).size() + "개" : String.valueOf(value);
        return text.length() > 80 ? text.substring(0, 80) + "…" : text;
    }

    /** 저장하고 다시 적용. 적용에 실패하면 파일을 되돌림 */
    private void apply(Player player, View view, View child, Consumer<ConfigEditor.Doc> change, String message) {
        Scheduler.runGlobal(darkforest.plugin(), () -> {
            String target = Reloads.targetOf(view.file(), String.valueOf(child.path().getFirst()));
            String error = null;
            String difference = "";
            try {
                ConfigEditor.Doc doc = editor.load(view.file());
                Object old = ConfigEditor.copy(doc.value(child.path()));
                change.accept(doc);
                if (!secret(child)) difference = " (" + brief(old) + " → " + brief(doc.value(child.path())) + ")";
                String before = editor.save(view.file(), doc);
                try {
                    reloads.run(target == null ? "game" : target);
                } catch (RuntimeException e) {
                    editor.write(view.file(), before);
                    reloads.run(target == null ? "game" : target);
                    throw e;
                }
            } catch (IOException | RuntimeException e) {
                darkforest.plugin().getLogger().log(Level.WARNING, "관리자 화면에서 설정을 바꾸지 못했습니다: " + view.file() + " " + child.location(), e);
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String failure = error;
            window.log(player, "설정 변경: " + view.file() + " " + child.location() + difference + (failure == null ? "" : " (실패해서 되돌림)"));
            Scheduler.runEntity(darkforest.plugin(), player, () -> {
                if (failure != null) Reply.fail(player, "적용하지 못해 되돌렸습니다: " + failure);
                else {
                    Reply.ok(player, child.location() + " " + message);
                    if (target == null) Reply.info(player, "인증 설정은 /darkforest reload auth 를 실행하면 적용됩니다. Discord 봇이 다시 켜집니다.");
                }
                open(player, view);
            });
        });
    }
}
