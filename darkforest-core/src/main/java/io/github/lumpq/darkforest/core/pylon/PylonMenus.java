package io.github.lumpq.darkforest.core.pylon;

import org.bukkit.inventory.ItemStack;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.common.gui.ClickSounds;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.common.gui.MenuWindow;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.team.GameService;
import io.github.lumpq.darkforest.core.text.Names;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.pylon.Pylon;
import io.github.lumpq.darkforest.pylon.PylonButton;
import io.github.lumpq.darkforest.pylon.PylonFeature;
import io.github.lumpq.darkforest.pylon.event.PylonMenuOpenEvent;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Bukkit;
import org.bukkit.EntityEffect;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** 활성화된 파일런을 열었을 때의 메뉴와 하위 창. 모양과 비용은 pylon.yml에서 읽습니다. */
public final class PylonMenus {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final PylonService pylons;
    private final FamilyService families;
    private final ScoutService scout;
    /** 토템 연출. Paper는 PROTECTED_FROM_DEATH로 이름을 바꿨고 Spigot은 TOTEM_RESURRECT를 씀 */
    private static final Optional<EntityEffect> TOTEM = Arrays.stream(EntityEffect.values())
            .filter(effect -> effect.name().equals("PROTECTED_FROM_DEATH") || effect.name().equals("TOTEM_RESURRECT")).findFirst();

    private final MenuWindow window;
    private final UpgradeMenu upgrades;
    /** 뽑혔지만 아직 연출이 끝나지 않은 추첨 */
    private final Set<Draw> pending = ConcurrentHashMap.newKeySet();

    public PylonMenus(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.pylons = darkforest.pylonService();
        this.families = darkforest.familyService();
        this.scout = new ScoutService(darkforest);
        this.window = new MenuWindow(darkforest, "pylon.yml");
        this.upgrades = new UpgradeMenu(darkforest, pylons, window, player -> pylon -> access(player, pylon, PylonFeature.UPGRADE), this::openMain, (player, action) -> later(player, ignored -> action.run()));
    }

    public ScoutService scout() { return scout; }
    private FileConfiguration config() { return plugin.getConfig(); }
    private ConfigurationSection menu(String name) { return config().getConfigurationSection("pylon-menu." + name); }

    // ------------------------------------------------------------ 공통
    private SnowGui window(Player player, ConfigurationSection s, Var vars) { return window(player, s, vars, List.of(), ""); }

    /** @param slots 보여 줄 버튼의 칸. 줄 수에 맞는 배경이 있으면 이 칸에만 테두리를 그림 */
    private SnowGui window(Player player, ConfigurationSection s, Var vars, List<Integer> slots, String frame) { return clicks(pylons, window.open(player, s, vars, slots, frame), s); }

    /** 버튼을 누를 때 소리를 냄. 빈칸과 채움 아이템은 제외 */
    static SnowGui clicks(PylonService pylons, SnowGui gui, ConfigurationSection s) {
        Material filler = Material.matchMaterial(s.getString("filler.material", "GRAY_STAINED_GLASS_PANE"));
        return gui.id(ClickSounds.OWN).onClick(click -> {
            ItemStack item = click.clicked();
            if (!ItemUtil.isEmpty(item) && item.getType() != filler) pylons.sound(click.player(), "click");
        });
    }
    private SnowItem icon(Player player, ConfigurationSection s, Var vars) { return window.icon(player, s, vars); }

    /** 돌아가기 버튼과, 켜져 있고 볼 수 있는 항목의 칸 */
    private static List<Integer> shown(ConfigurationSection s, String group, boolean leader) {
        List<Integer> slots = new ArrayList<>();
        if (s.getBoolean("back.enabled", s.isConfigurationSection("back"))) slots.add(s.getInt("back.slot", 0));
        ConfigurationSection entries = s.getConfigurationSection(group);
        if (entries != null) for (String id : entries.getKeys(false)) {
            ConfigurationSection entry = entries.getConfigurationSection(id);
            if (entry != null && entry.getBoolean("enabled", true) && (leader || !entry.getBoolean("leader-only", false))) slots.add(entry.getInt("slot", -1));
        }
        return slots;
    }

    /** 설정에서 숨긴 좌표와 거리 줄을 뺀 아이템 */
    private SnowItem located(Player player, ConfigurationSection s, Var vars) {
        ConfigItem item = ConfigItem.parse(s, Material.PAPER, plugin.getLogger(), false, "pylon.yml");
        if (item == null) return icon(player, null, vars);
        List<String> lore = item.lore();
        if (!pylons.coordinates("game")) lore = Coordinates.without(Coordinates.without(lore, "<location>"), "<world>");
        if (!pylons.coordinates("distance")) lore = Coordinates.without(lore, "<distance>");
        return new ConfigItem(item.material(), item.name(), lore, item.hideTooltip(), item.texture()).build(vars, Map.of(), Set.of(), darkforest.textures().visibleTo(player));
    }

    private void back(SnowGui gui, Player player, ConfigurationSection s, PylonData pylon) {
        ConfigurationSection button = s.getConfigurationSection("back");
        if (button == null || !button.getBoolean("enabled", true)) return;
        int slot = button.getInt("slot", 0);
        if (slot >= 0 && slot < s.getInt("rows", 3) * 9) {
            gui.set(slot, icon(player, button, Var.all()), click -> later(click.player(), p -> openMain(p, pylon)));
        }
    }

    /** 클릭 이벤트가 끝난 다음 틱에 다른 창을 엶 */
    private void later(Player player, Consumer<Player> action) {
        Scheduler.runEntity(plugin, player, () -> action.accept(player));
    }

    /** 창을 연 사이에 파일런이 꺼지거나 부서지거나 가문이 바뀌었는지 확인. 사용할 수 없으면 null */
    private FamilyData access(Player player, PylonData pylon, boolean leaderOnly) {
        FamilyData family = families.familyOf(player.getUniqueId());
        if (family == null || pylons.byId(pylon.id()) == null || !pylon.active() || !family.familyName().equalsIgnoreCase(pylon.family())) {
            pylons.notice().send(player, "menu-unavailable");
            later(player, Player::closeInventory);
            return null;
        }
        if (leaderOnly && !families.isLeader(player.getUniqueId())) {
            pylons.notice().send(player, "leader-only");
            return null;
        }
        return family;
    }

    private boolean leaderOnly(String entry) { return config().getBoolean("pylon-menu.main.items." + entry + ".leader-only", false); }

    /** 켜져 있고 리더 전용 조건을 만족하는지까지 확인 */
    private FamilyData access(Player player, PylonData pylon, PylonFeature feature) {
        if (pylons.feature(feature)) return access(player, pylon, leaderOnly(feature.id()));
        pylons.notice().send(player, "menu-unavailable");
        later(player, Player::closeInventory);
        return null;
    }

    // ------------------------------------------------------------ 메인
    /** @return 메뉴를 열었으면 true */
    public boolean openMain(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, false);
        if (family == null) return false;
        PylonMenuOpenEvent event = new PylonMenuOpenEvent(player, PylonService.view(pylon));
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;
        ConfigurationSection s = menu("main");
        int size = Math.clamp(s.getInt("rows", 3), 1, 6) * 9;
        boolean leader = families.isLeader(player.getUniqueId());
        List<Integer> slots = new ArrayList<>();
        List<Consumer<SnowGui>> buttons = new ArrayList<>();
        for (PylonFeature feature : PylonFeature.values()) {
            ConfigurationSection item = s.getConfigurationSection("items." + feature.id());
            if (item == null || !pylons.feature(feature) || !item.getBoolean("enabled", true) || (item.getBoolean("leader-only", false) && !leader)) continue;
            int slot = item.getInt("slot", -1);
            if (slot < 0 || slot >= size) continue;
            ConfigurationSection confirm = feature == PylonFeature.REDEEM ? item.getConfigurationSection("confirm") : null;
            slots.add(slot);
            buttons.add(gui -> gui.dynamic(slot, viewer -> icon(viewer, confirm != null && pylons.redeem().confirming(viewer) ? confirm : item, mainVars(family)),
                    click -> later(click.player(), p -> open(feature, p, pylon))));
        }
        custom(slots, buttons, s.getConfigurationSection("custom"), size, family, leader, pylon);
        for (PylonButton button : darkforest.pylons().buttons()) {
            Pylon view = PylonService.view(pylon);
            if (button.slot() < 0 || button.slot() >= size || !button.visible(player, view)) continue;
            slots.add(button.slot());
            buttons.add(gui -> gui.dynamic(button.slot(), viewer -> SnowItem.of(button.icon(viewer, view)), click -> later(click.player(), p -> {
                if (access(p, pylon, false) != null) button.click(p, PylonService.view(pylon));
            })));
        }
        SnowGui gui = window(player, s, Var.text("family", family.familyName()), slots.stream().distinct().toList(), "button");
        buttons.forEach(button -> button.accept(gui));
        gui.refreshEvery(20).open(player);
        return true;
    }

    private Var mainVars(FamilyData family) {
        long wait = scout.cooldown(family.familyName());
        return Var.all(Var.text("cost", recruitCost(family)), Var.text("count", darkforest.gameService() == null ? 0 : darkforest.gameService().banned(family).size()),
                Var.text("cooldown", wait <= 0 ? "사용 가능" : GameService.format(wait)), Var.text("members", family.participantCount()),
                Var.text("online", families.online(family).size()), Var.text("pylons", pylons.of(family.familyName()).size()), Var.text("lost", pylons.lost(family.familyName())), Var.text("expel", pylons.redeem().expelCount()),
                Var.text("family", family.familyName()));
    }

    private void open(PylonFeature feature, Player player, PylonData pylon) {
        switch (feature) {
            case RECRUIT -> openRecruit(player, pylon);
            case REVIVE -> openRevive(player, pylon);
            case SHOP -> openShop(player, pylon);
            case SCOUT -> useScout(player, pylon);
            case GIFT -> openGift(player, pylon);
            case STORAGE -> { if (access(player, pylon, PylonFeature.STORAGE) != null) pylons.storage().open(player, pylon, 0); }
            case MEMBERS -> openMembers(player, pylon);
            case PYLONS -> openPylons(player, pylon);
            case LOG -> openLog(player, pylon);
            case ALERTS -> openAlerts(player, pylon);
            case REDEEM -> { if (access(player, pylon, PylonFeature.REDEEM) != null) pylons.redeem().use(player); }
            case UPGRADE -> { if (access(player, pylon, PylonFeature.UPGRADE) != null) upgrades.open(player, pylon); }
        }
    }

    /** pylon-menu.main.custom 의 버튼. 누르면 정해 둔 명령어를 실행 */
    private void custom(List<Integer> slots, List<Consumer<SnowGui>> out, ConfigurationSection buttons, int size, FamilyData family, boolean leader, PylonData pylon) {
        if (buttons == null) return;
        for (String id : buttons.getKeys(false)) {
            ConfigurationSection button = buttons.getConfigurationSection(id);
            if (button == null || !button.getBoolean("enabled", true) || (button.getBoolean("leader-only", false) && !leader)) continue;
            int slot = button.getInt("slot", -1);
            if (slot < 0 || slot >= size) continue;
            slots.add(slot);
            out.add(gui -> gui.dynamic(slot, viewer -> icon(viewer, button, mainVars(family)), click -> later(click.player(), p -> {
                FamilyData current = access(p, pylon, button.getBoolean("leader-only", false));
                if (current == null) return;
                if (button.getBoolean("close", true)) p.closeInventory();
                run(button.getStringList("commands"), p, current);
            })));
        }
    }

    /** "player:"로 시작하면 플레이어가, 아니면 콘솔이 실행 */
    private void run(List<String> commands, Player player, FamilyData family) {
        for (String line : commands) {
            String command = line.strip().replace("<player>", player.getName()).replace("<family>", family.familyName());
            boolean own = command.startsWith("player:");
            if (own) command = command.substring(7).strip();
            String text = command.startsWith("/") ? command.substring(1) : command;
            if (text.isBlank()) continue;
            if (own) player.performCommand(text);
            else Scheduler.runGlobal(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), text));
        }
    }

    private void useScout(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.SCOUT);
        if (family == null) return;
        player.closeInventory();
        scout.use(player, family);
    }

    // ------------------------------------------------------------ 팀원 뽑기
    private enum Phase { IDLE, SPINNING, SLOWING, DONE }

    private static final class Draw {
        final UUID player;
        final String family;
        Phase phase = Phase.IDLE;
        List<Identity> candidates = List.of();
        Identity shown;
        Identity winner;
        int cost;
        Material material;

        Draw(UUID player, String family) {
            this.player = player;
            this.family = family;
        }
    }

    /** 멤버(리더 제외)가 늘 때마다 multiplier배 */
    int recruitCost(FamilyData family) {
        double cost = config().getInt("pylon.recruit.cost.amount", 64) * Math.pow(Math.max(1, config().getDouble("pylon.recruit.cost.multiplier", 2)), family.members().size());
        int max = config().getInt("pylon.recruit.cost.max", 0);
        return pylons.upgrades().discounted(family.familyName(), "recruit-discount", (int) Math.min(max > 0 ? max : Integer.MAX_VALUE, Math.ceil(cost)));
    }

    private Material material(String path, Material fallback) {
        Material material = Material.matchMaterial(config().getString(path, fallback.name()));
        return material == null || !material.isItem() ? fallback : material;
    }

    private List<Identity> candidates() {
        Set<UUID> reserved = new HashSet<>();
        for (Draw draw : pending) if (draw.winner != null) reserved.add(draw.winner.uniqueId());
        boolean online = config().getBoolean("pylon.recruit.online-only", false);
        return families.identities().stream().filter(identity -> families.store().containing(identity.name()) == null
                && !reserved.contains(identity.uniqueId()) && (!online || Bukkit.getPlayer(identity.uniqueId()) != null)).toList();
    }

    private void openRecruit(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.RECRUIT);
        if (family == null) return;
        ConfigurationSection s = menu("recruit");
        Draw draw = new Draw(player.getUniqueId(), family.familyName());
        SnowGui gui = window(player, s, Var.text("family", family.familyName()));
        back(gui, player, s, pylon);
        gui.dynamic(s.getInt("draw-slot", 13), viewer -> drawIcon(viewer, s, draw), click -> clickDraw(click, pylon, draw, gui));
        gui.onClose(session -> {
            if (draw.phase == Phase.SPINNING) draw.phase = Phase.IDLE;
            if (draw.phase == Phase.SLOWING) complete(draw); // 창을 닫아도 뽑힌 결과는 그대로 적용
        });
        gui.open(player);
    }

    private SnowItem drawIcon(Player viewer, ConfigurationSection s, Draw draw) {
        FamilyData family = families.store().byName(draw.family);
        Material material = material("pylon.recruit.cost.material", Material.DIAMOND);
        Var vars = Var.all(Var.text("cost", family == null ? 0 : recruitCost(family)), Var.mini("material", Names.material(material)),
                Var.text("candidates", candidates().size()), Var.text("player", draw.shown == null ? "" : draw.shown.name()));
        String state = switch (draw.phase) {
            case IDLE -> "idle";
            case SPINNING -> "spinning";
            case SLOWING -> "slowing";
            case DONE -> "done";
        };
        SnowItem item = icon(viewer, s.getConfigurationSection(state), vars);
        return draw.shown == null || draw.phase == Phase.IDLE ? item : item.skullOwner(Bukkit.getOfflinePlayer(draw.shown.uniqueId()));
    }

    private void clickDraw(GuiClick click, PylonData pylon, Draw draw, SnowGui gui) {
        Player player = click.player();
        FamilyData family = access(player, pylon, PylonFeature.RECRUIT);
        if (family == null || draw.phase == Phase.SLOWING || draw.phase == Phase.DONE) return;
        Material material = material("pylon.recruit.cost.material", Material.DIAMOND);
        boolean blocks = config().getBoolean("pylon.recruit.cost.accept-blocks", true);
        int cost = recruitCost(family);
        List<Identity> candidates = candidates();
        Var vars = Var.all(Var.text("cost", cost), Var.mini("material", Names.material(material)));
        if (families.full(family)) {
            pylons.notice().send(player, "recruit-full", Var.text("max", families.maxMembers(family)));
            return;
        }
        if (candidates.isEmpty()) {
            pylons.notice().send(player, "recruit-empty");
            return;
        }
        if (Payment.count(player, material, blocks) < cost) {
            pylons.notice().send(player, "not-enough", vars);
            return;
        }
        if (draw.phase == Phase.IDLE) {
            draw.candidates = candidates;
            draw.phase = Phase.SPINNING;
            spin(player, draw, gui, -1);
            return;
        }
        // 두 번째 클릭: 비용을 받고 당첨자를 정한 뒤 천천히 멈춤
        Identity winner = pick(family, candidates);
        if (winner == null || !Payment.take(player, material, cost, blocks)) return;
        draw.candidates = candidates;
        draw.winner = winner;
        draw.cost = cost;
        draw.material = material;
        draw.phase = Phase.SLOWING;
        pending.add(draw);
    }

    /** @param step 멈추기 시작한 뒤 지난 단계. 아직 돌고 있으면 -1 */
    private void spin(Player player, Draw draw, SnowGui gui, int step) {
        if (draw.phase != Phase.SPINNING && draw.phase != Phase.SLOWING) return;
        List<Integer> slow = config().getIntegerList("pylon.recruit.animation.slow-down-ticks");
        int next = draw.phase == Phase.SLOWING ? step + 1 : -1;
        boolean last = draw.phase == Phase.SLOWING && next >= slow.size();
        Identity before = draw.shown;
        draw.shown = last ? draw.winner : draw.candidates.get(ThreadLocalRandom.current().nextInt(draw.candidates.size()));
        if (!last && draw.candidates.size() > 1 && draw.shown.equals(before)) draw.shown = draw.candidates.get((draw.candidates.indexOf(before) + 1) % draw.candidates.size());
        if (last) draw.phase = Phase.DONE;
        gui.refresh(player);
        String sound = config().getString(last ? "pylon.recruit.animation.finish-sound" : "pylon.recruit.animation.tick-sound", "");
        if (!sound.isBlank()) TextUtil.playSound(player, sound, 0.6f, last ? 1f : 1.4f);
        if (last) {
            complete(draw);
            return;
        }
        int delay = next < 0 ? config().getInt("pylon.recruit.animation.spin-ticks", 2) : slow.get(next);
        Scheduler.runEntityLater(plugin, player, () -> spin(player, draw, gui, next), Math.max(1, delay));
    }

    private Identity pick(FamilyData family, List<Identity> candidates) {
        double fallback = config().getDouble("pylon.recruit.algorithm.default-rating", 3.0);
        List<Double> members = new ArrayList<>();
        for (String name : family.participants()) members.add(rating(families.identity(name), fallback));
        return RecruitAlgorithm.pick(RecruitAlgorithm.weigh(candidates, identity -> rating(identity, fallback), members,
                config().getDouble("pylon.recruit.algorithm.target-average", 4.0), config().getDouble("pylon.recruit.algorithm.strength", 1.0),
                config().getString("pylon.recruit.algorithm.weight", "1 + strength * (count - rank) / count")), ThreadLocalRandom.current().nextDouble());
    }

    /** 유저 평가의 평균 별점. 평가가 없거나 인증을 껐으면 기본값 */
    private double rating(Identity identity, double fallback) {
        AuthUser user = identity == null || !families.linked() ? null : darkforest.auth().store().byUuid(identity.uniqueId());
        return user == null ? fallback : user.averageRating(config().getString("pylon.recruit.algorithm.sessions", "latest").equalsIgnoreCase("latest")).orElse(fallback);
    }

    private void complete(Draw draw) {
        if (!pending.remove(draw)) return;
        if (!plugin.isEnabled()) {
            families.addMember(draw.family, draw.winner.name());
            return;
        }
        Scheduler.runAsync(plugin, () -> {
            FamilyService.Result result = families.addMember(draw.family, draw.winner.name());
            FamilyData family = families.store().byName(draw.family);
            Player player = Bukkit.getPlayer(draw.player);
            if (!result.ok()) { // 그사이 다른 가문에 들어갔거나 인원이 찬 경우
                if (player != null) Scheduler.runEntity(plugin, player, () -> {
                    Payment.give(player, draw.material, draw.cost);
                    pylons.notice().send(player, "recruit-failed", Var.text("reason", result.message()));
                });
                return;
            }
            if (family == null) return;
            Var[] vars = {Var.text("player", draw.winner.name()), Var.text("family", family.familyName())};
            pylons.alert(family, "recruited", vars);
            pylons.record(family.familyName(), "recruited", draw.winner.name(), "", "");
            Player recruit = Bukkit.getPlayer(draw.winner.uniqueId());
            if (recruit != null && darkforest.game().isRunning() && config().getBoolean("pylon.recruit.teleport", true)) darkforest.gameService().place(recruit, family, false);
        });
    }

    // ------------------------------------------------------------ 부활
    /** 남은 시간에 비례하고, 죽을 때마다 multiplier배 */
    static int reviveCost(int base, double multiplier, long remaining, long total, int deaths) {
        if (total <= 0) return base;
        double cost = base * Math.clamp((double) remaining / total, 0, 1) * Math.pow(Math.max(1, multiplier), Math.max(0, deaths - 1));
        return (int) Math.clamp(Math.ceil(cost - 1e-9), 1, Integer.MAX_VALUE);
    }

    private int reviveCost(GameService.Banned banned, String family) {
        return pylons.upgrades().discounted(family, "revive-discount", reviveCost(config().getInt("pylon.revive.cost." + (banned.leader() ? "leader" : "member"), 32),
                config().getDouble("pylon.revive.cost.multiplier-per-death", 2), banned.remaining(), banned.total(), banned.deaths()));
    }

    private void openRevive(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.REVIVE);
        if (family == null) return;
        ConfigurationSection s = menu("revive");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()));
        back(gui, player, s, pylon);
        Material material = material("pylon.revive.cost.material", Material.EMERALD);
        gui.paginate(() -> darkforest.gameService().banned(family), slots(s), (viewer, banned) -> icon(viewer, s.getConfigurationSection("dead"),
                        Var.all(Var.text("player", banned.name()), Var.text("time", GameService.format(banned.remaining())), Var.text("deaths", banned.deaths()),
                                Var.text("role", banned.leader() ? "리더" : "구성원"), Var.text("cost", reviveCost(banned, family.familyName())), Var.mini("material", Names.material(material))))
                        .skullOwner(Bukkit.getOfflinePlayer(banned.id())),
                (click, banned) -> {
                    FamilyData current = access(click.player(), pylon, PylonFeature.REVIVE);
                    if (current != null) revive(click, current, banned.id(), material);
                });
        pages(gui, player, s, darkforest.gameService().banned(family).isEmpty());
        gui.refreshEvery(20).open(player);
    }

    private void revive(GuiClick click, FamilyData family, UUID id, Material material) {
        Player player = click.player();
        GameService.Banned banned = darkforest.gameService().banned(family).stream().filter(entry -> entry.id().equals(id)).findFirst().orElse(null);
        if (banned == null) return;
        int cost = reviveCost(banned, family.familyName());
        if (!Payment.take(player, material, cost, config().getBoolean("pylon.revive.cost.accept-blocks", true))) {
            pylons.notice().send(player, "not-enough", Var.text("cost", cost), Var.mini("material", Names.material(material)));
            return;
        }
        if (!darkforest.gameService().revive(id)) {
            Payment.give(player, material, cost);
            return;
        }
        Var[] vars = {Var.text("player", banned.name()), Var.text("reviver", pylons.nameOf(player)), Var.text("family", family.familyName())};
        pylons.alert(family, "revived", vars);
        pylons.record(family.familyName(), "revived", banned.name(), "", "");
        boolean close = config().getBoolean("pylon.revive.close-menu", true);
        if (!close) click.refresh();
        later(player, viewer -> {
            if (close) viewer.closeInventory();
            // 불사의 토템이 발동할 때의 화면 연출. 소리와 파티클도 클라이언트가 함께 냄
            if (config().getBoolean("pylon.revive.totem-animation", true)) TOTEM.ifPresent(viewer::playEffect);
        });
    }

    private static int[] slots(ConfigurationSection s) {
        int size = Math.clamp(s.getInt("rows", 3), 1, 6) * 9;
        return s.getIntegerList("slots").stream().mapToInt(Integer::intValue).filter(slot -> slot >= 0 && slot < size).toArray();
    }

    /** 비어 있을 때의 안내와 이전·다음 버튼 */
    private void pages(SnowGui gui, Player player, ConfigurationSection s, boolean nothing) {
        ConfigurationSection empty = s.getConfigurationSection("empty");
        if (empty != null && nothing) gui.set(empty.getInt("slot", 13), icon(player, empty, Var.all()));
        if (s.getInt("previous.slot", -1) >= 0) gui.prevPage(s.getInt("previous.slot"), icon(player, s.getConfigurationSection("previous"), Var.all()));
        if (s.getInt("next.slot", -1) >= 0) gui.nextPage(s.getInt("next.slot"), icon(player, s.getConfigurationSection("next"), Var.all()));
    }

    // ------------------------------------------------------------ 구성원 목록
    private record Member(String name, UUID id, boolean leader, boolean online, long banned) {
        String state() { return banned > 0 ? "dead" : online ? "online" : "offline"; }
    }

    /** 리더, 접속 중, 접속 종료, 사망 순서 */
    private List<Member> members(FamilyData family) {
        List<Member> members = new ArrayList<>();
        for (String name : family.participants()) {
            Identity identity = families.identity(name);
            UUID id = identity == null ? null : identity.uniqueId();
            members.add(new Member(name, id, family.isLeader(name), id != null && Bukkit.getPlayer(id) != null,
                    id == null || darkforest.gameService() == null ? 0 : darkforest.gameService().remaining(id)));
        }
        members.sort(Comparator.comparing((Member member) -> !member.leader()).thenComparing(member -> member.banned() > 0)
                .thenComparing(member -> !member.online()).thenComparing(Member::name, String.CASE_INSENSITIVE_ORDER));
        return members;
    }

    private void openMembers(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.MEMBERS);
        if (family == null) return;
        ConfigurationSection s = menu("members");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()));
        back(gui, player, s, pylon);
        gui.paginate(() -> {
            FamilyData current = families.store().byName(family.familyName());
            return current == null ? List.of() : members(current);
        }, slots(s), (viewer, member) -> {
            SnowItem item = icon(viewer, s.getConfigurationSection(member.state()), Var.all(Var.text("player", member.name()),
                    Var.text("role", member.leader() ? "리더" : "구성원"), Var.text("time", GameService.format(member.banned()))));
            return member.id() == null ? item : item.skullOwner(Bukkit.getOfflinePlayer(member.id()));
        }, (click, member) -> { });
        pages(gui, player, s, false);
        gui.refreshEvery(20).open(player);
    }

    // ------------------------------------------------------------ 파일런 목록
    private void openPylons(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.PYLONS);
        if (family == null) return;
        ConfigurationSection s = menu("pylons");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()));
        back(gui, player, s, pylon);
        gui.paginate(() -> java.util.stream.Stream.concat(pylons.of(family.familyName()).stream(), pylons.decoys().of(family.familyName()).stream()).toList(), slots(s), (viewer, entry) -> {
            var at = entry.location();
            boolean near = at != null && Objects.requireNonNull(at.getWorld()).equals(viewer.getWorld());
            String look = pylons.byId(entry.id()) == null ? "decoy" : pylons.main(family.familyName()) == entry ? "main" : entry.active() ? "active" : "inactive";
            return located(viewer, s.getConfigurationSection(look), Var.all(Var.mini("state", s.getString(entry.active() ? "state-active" : "state-inactive", "")), Var.text("location", entry.coordinates()),
                    Var.text("world", entry.world), Var.text("distance", near ? Math.round(at.distance(viewer.getLocation())) + "m" : "-")));
        }, (click, entry) -> { });
        pages(gui, player, s, false);
        gui.refreshEvery(20).open(player);
    }

    // ------------------------------------------------------------ 기록
    private void openLog(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.LOG);
        if (family == null) return;
        ConfigurationSection s = menu("log");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()));
        back(gui, player, s, pylon);
        gui.paginate(() -> pylons.log(family.familyName()), slots(s), (viewer, entry) -> {
            ConfigurationSection style = s.getConfigurationSection("entries." + entry.type());
            return located(viewer, style == null ? s.getConfigurationSection("entries.default") : style, Var.all(Var.text("type", entry.type()),
                    Var.text("player", entry.player().isEmpty() ? "-" : entry.player()), Var.text("family", entry.family().isEmpty() ? "-" : entry.family()),
                    Var.text("location", entry.location().isEmpty() ? "-" : entry.location()),
                    Var.text("time", GameService.format(Math.max(0, System.currentTimeMillis() - entry.time().toEpochMilli())))));
        }, (click, entry) -> { });
        pages(gui, player, s, pylons.log(family.familyName()).isEmpty());
        gui.refreshEvery(20).open(player);
    }

    // ------------------------------------------------------------ 알림 설정
    private void openAlerts(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.ALERTS);
        if (family == null) return;
        ConfigurationSection s = menu("alerts");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()), shown(s, "toggles", true), "button");
        back(gui, player, s, pylon);
        ConfigurationSection toggles = s.getConfigurationSection("toggles");
        if (toggles != null) for (String id : toggles.getKeys(false)) {
            ConfigurationSection toggle = toggles.getConfigurationSection(id);
            if (toggle == null || !toggle.getBoolean("enabled", true)) continue;
            int slot = toggle.getInt("slot", -1);
            if (slot < 0 || slot >= s.getInt("rows", 3) * 9) continue;
            List<String> alerts = toggle.getStringList("alerts");
            gui.dynamic(slot, viewer -> icon(viewer, toggle, Var.mini("state",
                    s.getString(off(family.familyName(), alerts) ? "state-off" : "state-on", ""))), click -> {
                FamilyData current = access(click.player(), pylon, PylonFeature.ALERTS);
                if (current == null) return;
                pylons.mute(current.familyName(), alerts, !off(current.familyName(), alerts));
                click.refresh();
            });
        }
        gui.open(player);
    }

    private boolean off(String family, List<String> alerts) { return !alerts.isEmpty() && alerts.stream().allMatch(alert -> pylons.muted(family, alert)); }

    // ------------------------------------------------------------ 경험치 상점
    private void openShop(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.SHOP);
        if (family == null) return;
        ConfigurationSection s = menu("shop");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()), shown(s, "offers", families.isLeader(player.getUniqueId())), "button");
        back(gui, player, s, pylon);
        ConfigurationSection offers = s.getConfigurationSection("offers");
        if (offers != null) for (String id : offers.getKeys(false)) {
            ConfigurationSection offer = offers.getConfigurationSection(id);
            if (offer == null || !offer.getBoolean("enabled", true)) continue;
            if (offer.getBoolean("leader-only", false) && !families.isLeader(player.getUniqueId())) continue;
            int slot = offer.getInt("slot", -1);
            if (slot < 0 || slot >= s.getInt("rows", 3) * 9) continue;
            int levels = pylons.upgrades().discounted(family.familyName(), "shop-discount", Math.max(0, offer.getInt("levels", 30)));
            gui.dynamic(slot, viewer -> icon(viewer, offer, Var.all(Var.text("levels", levels), Var.text("have", viewer.getLevel()))).amount(Math.clamp(offer.getInt("display-amount", 1), 1, 64)), click -> {
                Player buyer = click.player();
                FamilyData current = access(buyer, pylon, PylonFeature.SHOP);
                if (current == null) return;
                if (buyer.getLevel() < levels) {
                    pylons.notice().send(buyer, "not-enough-levels", Var.text("levels", levels));
                    return;
                }
                buyer.setLevel(buyer.getLevel() - levels);
                for (Map<?, ?> reward : offer.getMapList("rewards")) reward(buyer, reward, id);
                run(offer.getStringList("commands"), buyer, current);
                pylons.notice().send(buyer, "bought", Var.text("levels", levels));
                click.refresh();
            });
        }
        gui.open(player);
    }

    private void reward(Player player, Map<?, ?> reward, String offer) {
        int amount = reward.get("amount") instanceof Number number ? Math.max(1, number.intValue()) : 1;
        if (reward.get("item") instanceof String id) {
            String item = id.toLowerCase(Locale.ROOT);
            if (item.equals(PylonService.ITEM)) pylons.give(player, amount);
            else if (darkforest.items().create(item, 1) != null) darkforest.items().give(player, item, amount);
            else plugin.getLogger().warning("[pylon.yml] shop.offers." + offer + ": 알 수 없는 아이템 " + id);
        } else if (reward.get("material") instanceof String name) {
            Material material = Material.matchMaterial(name);
            if (material != null && material.isItem()) Payment.give(player, material, amount);
            else plugin.getLogger().warning("[pylon.yml] shop.offers." + offer + ": 알 수 없는 재료 " + name);
        }
    }

    // ------------------------------------------------------------ 선물보관함
    private void openGift(Player player, PylonData pylon) {
        FamilyData family = access(player, pylon, PylonFeature.GIFT);
        if (family == null) return;
        ConfigurationSection s = menu("gift");
        SnowGui gui = window(player, s, Var.text("family", family.familyName()));
        back(gui, player, s, pylon);
        for (String id : pylons.gifts().ids()) {
            ConfigurationSection item = s.getConfigurationSection("items." + id);
            if (item == null) continue;
            gui.dynamic(item.getInt("slot", 13), viewer -> icon(viewer, item, Var.text("amount", pylons.gifts().amount(family.familyName(), id))), click -> {
                FamilyData current = access(click.player(), pylon, PylonFeature.GIFT);
                if (current == null) return;
                int wanted = click.isShift() ? Integer.MAX_VALUE : click.isRight() ? 1 : 64;
                int amount = pylons.gifts().withdraw(current.familyName(), id, Math.min(wanted, space(click.player(), id)));
                if (amount == 0) pylons.notice().send(click.player(), pylons.gifts().amount(current.familyName(), id) == 0 ? "gift-empty" : "inventory-full");
                else darkforest.items().giveDirect(click.player(), id, amount);
                click.refresh();
            });
        }
        gui.open(player);
    }

    /** 인벤토리에 더 들어가는 개수 */
    private int space(Player player, String id) {
        var sample = darkforest.items().create(id, 1);
        if (sample == null) return 0;
        int space = 0;
        for (var item : player.getInventory().getStorageContents()) {
            if (io.github.lumpq.darkforest.core.util.ItemUtil.isEmpty(item)) space += sample.getMaxStackSize();
            else if (item.isSimilar(sample)) space += Math.max(0, sample.getMaxStackSize() - item.getAmount());
        }
        return space;
    }

    public void shutdown() {
        scout.shutdown();
        for (Draw draw : List.copyOf(pending)) complete(draw);
    }
}
