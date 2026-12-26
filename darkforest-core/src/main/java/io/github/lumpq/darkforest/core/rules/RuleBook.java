package io.github.lumpq.darkforest.core.rules;

import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.text.Names;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 설정값을 사람이 읽는 게임 규칙으로 바꿉니다. 꺼진 기능은 적지 않습니다. 토큰이나 채널 ID처럼 공개하면 안 되는 값은 읽지 않습니다.
 * 규칙의 ID는 설정이 바뀌었을 때 무엇이 달라졌는지 비교하는 데 쓰므로 함부로 바꾸지 않습니다.
 */
final class RuleBook {
    record Rule(String id, String text) {}
    record Section(String id, String title, List<Rule> rules) {}

    private final ConfigurationSection c;
    private final ConfigurationSection enhance;
    private final ConfigurationSection enchant;
    private final ConfigurationSection items;
    private final List<Section> sections = new ArrayList<>();
    private List<Rule> now;

    /**
     * @param main config, world, players, team, pylon.yml을 합친 설정
     * @param items items.yml
     */
    RuleBook(ConfigurationSection main, ConfigurationSection enhance, ConfigurationSection enchant, ConfigurationSection items) {
        this.c = main;
        this.enhance = enhance;
        this.enchant = enchant;
        this.items = items;
    }

    List<Section> build() {
        boolean families = on("family.enabled");
        boolean game = families && on("game.enabled");
        boolean pylon = families && on("pylon.enabled");
        if (families) family();
        if (game) game();
        if (pylon) pylon();
        if (pylon) zone();
        if (pylon) destroy();
        if (game) death(pylon);
        if (pylon) features();
        chat(game, pylon);
        materials();
        items();
        world();
        end();
        hours();
        if (on("avatar.enabled")) avatar();
        equipment();
        extra();
        List<String> hidden = c.getStringList("rules.hidden-sections");
        sections.removeIf(section -> section.rules().isEmpty() || hidden.contains(section.id()));
        return sections;
    }

    // ------------------------------------------------------------ 도구
    private void section(String id, String title) {
        now = new ArrayList<>();
        sections.add(new Section(id, title, now));
    }

    private void add(String id, String text) { now.add(new Rule(sections.getLast().id() + "." + id, text)); }
    private void addIf(boolean condition, String id, String text) { if (condition) add(id, text); }
    private boolean on(String path) { return c.getBoolean(path); }
    private String text(String path) { return c.getString(path, "").trim(); }
    private Duration duration(String path) { return Durations.parse(c.getString(path, "0"), Duration.ZERO); }
    private String time(String path) { return Durations.format(duration(path)); }

    static String number(double value) { return value == Math.rint(value) && Math.abs(value) < 1e15 ? String.valueOf((long) value) : String.valueOf(Math.round(value * 1000) / 1000.0); }
    static String plain(String mini) { return mini == null ? "" : mini.replaceAll("<[^<>]*>", "").strip(); }

    /** 받침이 있으면 첫 번째, 없으면 두 번째 조사를 붙임 */
    static String josa(String word, String closed, String open) {
        char last = word.isEmpty() ? ' ' : word.charAt(word.length() - 1);
        boolean has = last >= '가' && last <= '힣' ? (last - '가') % 28 != 0 : "0136780lmnrLMNR".indexOf(last) >= 0;
        return word + (has ? closed : open);
    }

    /** 재질 이름이나 items.yml의 ID */
    private String item(String name) {
        String custom = items.getString("custom." + name + ".name");
        if (custom != null) return plain(custom);
        Material material = Material.getMaterial(name.toUpperCase(Locale.ROOT));
        if (material != null) return Names.korean(material);
        return name.equalsIgnoreCase("*SHULKER_BOX") ? "모든 셜커 상자" : name;
    }

    private String itemList(List<String> names) { return names.stream().map(this::item).collect(Collectors.joining(", ")); }

    /** "haste:3" → 성급함 III */
    static String effects(List<String> effects) {
        return effects.stream().map(entry -> {
            String[] part = entry.trim().toLowerCase(Locale.ROOT).split(":");
            int level = part.length > 1 && part[1].trim().matches("\\d{1,3}") ? Integer.parseInt(part[1].trim()) : 1;
            String[] roman = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
            return Names.korean("effect.minecraft." + part[0].trim().replace(' ', '_')) + " " + (level >= 1 && level <= 10 ? roman[level - 1] : level);
        }).collect(Collectors.joining(", "));
    }

    private static String percent(double chance) { return number(chance * 100) + "%"; }

    private static String schedule(Map<?, ?> entry) {
        String length = Durations.format(Durations.parse(String.valueOf(entry.get("duration")), Duration.ZERO));
        String at = clock(entry.get("time"));
        return switch (String.valueOf(entry.get("type")).toUpperCase(Locale.ROOT)) {
            case "DAILY" -> "매일 " + at + "부터 " + length;
            case "WEEKLY" -> "매주 " + day(String.valueOf(entry.get("day-of-week"))) + " " + at + "부터 " + length;
            case "MONTHLY" -> "매월 " + entry.get("day-of-month") + "일 " + at + "부터 " + length;
            case "FIXED" -> clock(entry.get("start")) + "부터 " + clock(entry.get("end")) + "까지";
            default -> "";
        };
    }

    private static String clock(Object value) { return String.valueOf(value).replaceFirst("(\\d{1,2}:\\d{2}):00$", "$1"); }

    private static String day(String name) {
        return switch (name.toUpperCase(Locale.ROOT)) {
            case "MONDAY" -> "월요일";
            case "TUESDAY" -> "화요일";
            case "WEDNESDAY" -> "수요일";
            case "THURSDAY" -> "목요일";
            case "FRIDAY" -> "금요일";
            case "SATURDAY" -> "토요일";
            case "SUNDAY" -> "일요일";
            default -> name;
        };
    }

    private String schedules(String path) {
        return c.getMapList(path).stream().filter(entry -> !Boolean.FALSE.equals(entry.get("enabled"))).map(RuleBook::schedule).filter(line -> !line.isBlank()).collect(Collectors.joining(", "));
    }

    // ------------------------------------------------------------ 가문과 팀 게임
    private void family() {
        section("family", "가문");
        int max = c.getInt("family.max-members");
        add("max", max == 0 ? "가문의 인원에는 제한이 없습니다." : "한 가문의 최대 인원은 리더를 포함해 " + max + "명입니다.");
        add("one", "한 사람은 한 가문에만 들어갈 수 있습니다.");
        addIf(on("auth.enabled"), "auth", "Discord에서 등록한 사람만 접속할 수 있습니다.");
        addIf(on("family.require-membership"), "membership", "가문에 속하지 않으면 접속할 수 없습니다.");
        addIf(on("family.skin.follow-leader"), "skin", "구성원은 모두 리더와 같은 스킨으로 보입니다.");
        addIf(on("family.nether.enabled"), "nether", "네더는 가문마다 따로 있습니다.");
        if (!on("family.vote.enabled")) return;
        Map<String, String> kinds = new LinkedHashMap<>();
        kinds.put("leader", "리더 교체");
        kinds.put("kick", "구성원 추방");
        kinds.put("question", "의견 묻기");
        for (var kind : kinds.entrySet()) {
            String path = "family.vote.types." + kind.getKey() + ".";
            if (!on(path + "enabled")) continue;
            double pass = c.getDouble(path + "pass", c.getDouble("family.vote.pass"));
            double quorum = c.getDouble(path + "quorum", c.getDouble("family.vote.quorum"));
            add("vote-" + kind.getKey(), "가문 투표(" + kind.getValue() + "): " + (c.getString(path + "starter", c.getString("family.vote.starter", "")).equalsIgnoreCase("member") ? "구성원은 누구나" : "리더만") + " 시작할 수 있고, " + (quorum > 0 ? number(quorum) + "% 이상 참여하고 " : "") + (pass > 0 ? "그중 " + number(pass) + "% 이상 찬성하면" : "가장 많은 표를 받은 쪽으로") + " 정해집니다."
                    + (kind.getKey().equals("kick") && c.getBoolean(path + "leader-approval", c.getBoolean("family.vote.leader-approval")) ? " 마지막에 리더가 승인해야 합니다." : ""));
        }
    }

    private void game() {
        section("game", "게임 시작과 승리");
        add("spread", "게임이 시작되면 가문들은 서로 가장 먼 곳으로 흩어지고, 구성원은 함께 이동합니다.");
        int pylons = c.getInt("game.start.leader-pylons");
        addIf(pylons > 0 && on("pylon.enabled"), "start-pylon", "리더는 파일런 " + pylons + "개를 받고 시작합니다.");
        addIf(on("game.start.clear-inventory"), "clear", "시작할 때 인벤토리를 비웁니다.");
        if (!on("game.victory.enabled")) return;
        add("win", "마지막까지 남은 가문이 승리합니다.");
        addIf(on("game.victory.eliminate-without-pylon"), "eliminate", "파일런을 모두 잃은 가문은 바로 탈락합니다.");
        if (duration("game.victory.time-limit").isZero()) return;
        Map<String, String> names = Map.of("pylons", "가진 파일런", "destroyed", "파괴한 파일런", "kills", "처치", "members", "인원", "deaths", "적은 사망");
        add("limit", "제한 시간은 " + time("game.victory.time-limit") + "입니다. 시간이 지나면 " + c.getStringList("game.victory.time-limit-ranking").stream()
                .map(key -> names.getOrDefault(key.trim(), key)).collect(Collectors.joining(", ")) + " 순서로 비교해 승자를 정합니다.");
    }

    private void death(boolean pylon) {
        section("death", "죽음과 부활");
        boolean ban = on("game.death-ban.enabled");
        if (ban) {
            for (String role : List.of("leader", "member")) {
                String who = role.equals("leader") ? "리더" : "구성원";
                add(role, duration("game.death-ban.duration." + role).isZero() ? josa(who, "은", "는") + " 죽어도 바로 다시 접속할 수 있습니다."
                        : josa(who, "이", "가") + " 죽으면 " + time("game.death-ban.duration." + role) + " 동안 접속할 수 없습니다.");
            }
            addIf(pylon && on("game.death-ban.wait-for-pylon"), "wait", "가문에 파일런이 없을 때 죽은 구성원은 파일런이 다시 설치될 때까지 접속할 수 없습니다.");
            addIf(on("game.death-ban.include-avatar") && on("avatar.enabled"), "avatar", "접속을 끊은 자리에 남은 아바타가 죽어도 죽은 것으로 봅니다.");
        }
        if (pylon && on("game.respawn.at-first-pylon")) add("home", "부활하면 메인 파일런 근처의 지상에서 시작합니다. 메인 파일런은 가장 먼저 설치한 것이고, 부서지면 그다음에 설치한 것이 메인이 됩니다.");
        else addIf(on("game.respawn.at-family-spawn"), "home", "부활하면 가문의 시작 위치에서 시작합니다.");
        addIf(on("game.respawn.block-bed"), "bed", "침대와 리스폰 정박기로 부활 위치를 바꿀 수 없습니다.");
        if (pylon) {
            String when = on("game.ruin.only-after-first-pylon") ? "설치한 파일런이 모두 사라진 동안" : "파일런을 아직 설치하지 않았거나 모두 사라진 동안";
            if (on("game.ruin.enabled")) add("ruin", "가문의 파멸: " + when + " 리더가 죽으면 가문이 삭제되고 리더 자격도 사라집니다. 다시 참여하려면 다른 가문의 팀원으로 뽑혀야 합니다.");
            if (on("game.ruin.enabled")) addIf(!duration("game.ruin.without-pylon.limit").isZero(), "ruin-time", "가문에 파일런이 하나도 없이 " + time("game.ruin.without-pylon.limit") + "을 보내도 가문이 파멸합니다."
                    + (on("game.ruin.without-pylon.count-offline") ? "" : " 구성원이 한 명이라도 접속해 있는 시간만 세며,") + " 파일런을 설치하면 처음부터 다시 셉니다.");
            else addIf(ban, "no-ruin", "파일런이 없을 때 리더가 죽어도 가문은 사라지지 않습니다. 리더는 접속 제한이 끝난 뒤 돌아와 파일런을 다시 설치할 수 있습니다.");
            if (ban && on("pylon.features.revive")) {
                String cost = item(text("pylon.revive.cost.material"));
                add("revive", "죽은 구성원은 파일런에서 바로 부활시킬 수 있습니다. 비용은 최대 리더 " + cost + " " + c.getInt("pylon.revive.cost.leader") + "개, 구성원 " + c.getInt("pylon.revive.cost.member")
                        + "개이고 남은 시간이 짧을수록 줄어듭니다." + (c.getDouble("pylon.revive.cost.multiplier-per-death") > 1 ? " 다시 죽을 때마다 " + number(c.getDouble("pylon.revive.cost.multiplier-per-death")) + "배가 됩니다." : ""));
            }
        }
    }

    // ------------------------------------------------------------ 파일런
    private void pylon() {
        section("pylon", "파일런 설치");
        String height = text("pylon.place.height").matches("-?\\d+") ? on("pylon.coordinates.game") ? "y=" + text("pylon.place.height") : "정해진 높이" : "해수면 높이";
        add("height", "파일런은 " + switch (text("pylon.place.height-rule").toLowerCase(Locale.ROOT)) {
            case "exact" -> height + "에만";
            case "at-or-above" -> height + "와 그보다 높은 곳에만";
            default -> height + "와 그보다 낮은 곳에만";
        } + " 설치할 수 있습니다.");
        addIf(on("pylon.barrier"), "sky", "파일런 위로는 하늘까지 아무 블록도 없어야 하고, 설치한 뒤에도 그 위에 블록을 놓을 수 없습니다.");
        add("activate", "아래에 신호기 피라미드를 " + Math.max(1, c.getInt("pylon.required-tier")) + "단까지 쌓아 신호기가 켜지면 활성화됩니다.");
        addIf(on("pylon.place.inside-own-zone"), "inside", "두 번째 파일런부터는 " + (on("pylon.place.require-active-zone") ? "활성화된 " : "") + "우리 파일런의 보호 구역 안에만 설치할 수 있습니다.");
        addIf(on("pylon.place.deny-in-enemy-zone"), "enemy", "다른 가문의 보호 구역에는 설치할 수 없습니다.");
        addIf(on("pylon.place.leader-only"), "leader", "리더만 설치할 수 있습니다.");
        int limit = c.getInt("pylon.place.max-per-family");
        add("limit", limit > 0 ? "한 가문은 파일런을 " + limit + "개까지 설치할 수 있습니다." : "설치할 수 있는 파일런 개수에는 제한이 없습니다.");
        if (!on("pylon.crafting.enabled")) {
            add("craft", "파일런과 신호기는 제작할 수 없습니다.");
            return;
        }
        Map<String, Integer> need = new LinkedHashMap<>();
        for (String line : c.getStringList("pylon.crafting.shape")) for (char symbol : line.toCharArray()) {
            String ingredient = c.getString("pylon.crafting.ingredients." + symbol);
            if (ingredient != null) need.merge(ingredient, 1, Integer::sum);
        }
        add("craft", "제작대에서 " + need.entrySet().stream().map(entry -> item(entry.getKey()) + " " + entry.getValue() + "개").collect(Collectors.joining(", ")) + "로 파일런 " + Math.max(1, c.getInt("pylon.crafting.amount")) + "개를 만들 수 있습니다.");
    }

    private void zone() {
        section("zone", "보호 구역");
        String size = number(c.getDouble("pylon.zone.size"));
        add("size", "활성화된 파일런을 중심으로 " + size + "×" + size + "칸이 보호 구역이 됩니다. 높이 제한은 없습니다.");
        List<String> own = c.getStringList("pylon.zone.family-effects");
        List<String> enemy = c.getStringList("pylon.zone.enemy-effects");
        addIf(!own.isEmpty(), "own", "우리 가문은 구역 안에서 " + effects(own) + " 효과를 받습니다.");
        addIf(!enemy.isEmpty(), "enemy", "다른 가문은 구역 안에서 " + effects(enemy) + " 효과를 받습니다.");
        add("alert", "다른 가문이 들어오면 가문 전체에게 알립니다.");
    }

    private void destroy() {
        section("destroy", "파일런 파괴와 합병");
        add("who", on("pylon.break.leader-only") ? "파일런은 가문의 리더만 부술 수 있습니다." : "가문에 속한 사람은 누구나 파일런을 부술 수 있습니다.");
        add("explosion", "폭발이나 몹으로는 부서지지 않습니다.");
        addIf(!on("pylon.break.allow-own"), "own", "우리 가문의 파일런은 부술 수 없습니다.");
        add("drop", switch (text("pylon.break.drop").toLowerCase(Locale.ROOT)) {
            case "always" -> "부서진 파일런은 언제나 아이템으로 떨어집니다.";
            case "never" -> "부서진 파일런은 아이템으로 돌아오지 않습니다.";
            default -> "우리 가문의 파일런을 직접 부수면 아이템으로 돌아오지만, 적에게 부서지면 사라집니다.";
        });
        addIf(on("pylon.storage.drop-on-destroy"), "storage", "파일런이 부서지면 창고에 든 아이템이 모두 떨어집니다.");
        if (on("pylon.decoy.enabled")) {
            int limit = c.getInt("pylon.decoy.max-per-family");
            add("decoy", "미끼 파일런: 겉모습이 진짜와 같은 가짜 파일런을 " + (limit > 0 ? "가문마다 " + limit + "개까지 " : "") + "설치할 수 있습니다. 가문의 파일런으로 세지 않으므로 부서져도 합병되지 않고, 부활 위치도 되지 않습니다.");
            List<String> trap = c.getStringList("pylon.decoy.trap.effects");
            addIf(!trap.isEmpty() && !duration("pylon.decoy.trap.duration").isZero(), "decoy-trap", "미끼 파일런을 부순 적은 " + time("pylon.decoy.trap.duration") + " 동안 " + effects(trap) + " 효과를 받습니다.");
        }
        add("merge", on("pylon.break.merge-on-last") ? "다른 가문이 마지막 파일런을 부수면, 파일런을 잃은 가문은 부순 가문에 합병되어 모두 그 가문의 구성원이 됩니다."
                : "마지막 파일런이 부서져도 합병되지 않습니다.");
        if (!on("pylon.features.redeem")) return;
        int expel = c.getInt("pylon.redeem.expel-members");
        add("redeem", (on("pylon.redeem.leader-only") ? "리더는" : "구성원은 누구나") + (on("pylon.redeem.require-loss") ? " 적에게 잃은 파일런 하나마다 한 번씩," : "")
                + (text("pylon.redeem.method").equalsIgnoreCase("vote") && on("family.vote.enabled") && on("family.vote.types.redeem.enabled") ? " 가문 투표로 정한 구성원 " : " 무작위로 고른 구성원 ") + expel + "명을 추방하고 파일런 "
                + c.getInt("pylon.redeem.amount") + "개를 다시 얻을 수 있습니다.");
    }

    private void features() {
        section("features", "파일런 기능");
        if (on("pylon.features.recruit")) {
            double multiplier = c.getDouble("pylon.recruit.cost.multiplier");
            add("recruit", "팀원 뽑기: 가문이 없는 사람 중 한 명을 무작위로 뽑습니다. 비용은 " + item(text("pylon.recruit.cost.material")) + " " + c.getInt("pylon.recruit.cost.amount") + "개"
                    + (multiplier > 1 ? "이고 구성원이 한 명 늘 때마다 " + number(multiplier) + "배가 됩니다." : "입니다."));
        }
        if (on("pylon.features.shop")) {
            ConfigurationSection offers = c.getConfigurationSection("pylon-menu.shop.offers");
            List<String> goods = new ArrayList<>();
            if (offers != null) for (String id : offers.getKeys(false)) {
                if (offers.getBoolean(id + ".enabled", true)) goods.add(plain(offers.getString(id + ".name", id)) + " " + offers.getInt(id + ".levels") + "레벨");
            }
            addIf(!goods.isEmpty(), "shop", "경험치 상점: " + String.join(", ", goods));
        }
        if (on("pylon.features.scout")) {
            add("scout", "정찰용 겉날개: 리더가 사용하면 " + time("pylon.scout.prepare") + " 뒤 " + number(c.getDouble("pylon.scout.radius")) + "칸 안의 구성원을 태우고 날아오릅니다. 폭죽 " + c.getInt("pylon.scout.rockets")
                    + "개를 받고, 다시 쓰려면 " + time("pylon.scout.cooldown") + "이 지나야 합니다.");
        }
        if (on("pylon.features.storage")) {
            int rows = c.getInt("pylon.storage.rows");
            int pages = Math.max(1, c.getInt("pylon.storage.pages"));
            List<String> blocked = c.getStringList("pylon.storage.blocked-items");
            add("storage", "파일런 창고: 파일런마다 " + rows * 9 * pages + "칸짜리 공용 창고가 있습니다." + (blocked.isEmpty() ? "" : " 넣을 수 없는 아이템: " + itemList(blocked)));
        }
        addIf(on("pylon.features.gift"), "gift", "선물보관함: 게임 중에 얻는 " + josa(itemList(c.getStringList("pylon.gift-box.items")), "은", "는") + " 가문의 보관함에 모이고 리더가 꺼냅니다.");
        if (on("pylon.features.upgrade")) add("last-stand", "마지막 저항: 파일런 강화를 끝까지 올리면 해금할 수 있습니다. 적에게 파일런을 잃어 " + Math.max(1, c.getInt("pylon.last-stand.pylons-left")) + "개만 남으면 " + time("pylon.last-stand.duration") + " 동안 구성원이 "
                + (on("pylon.last-stand.everywhere") ? "어디서나 " : "보호 구역 안에서 ") + effects(c.getStringList("pylon.last-stand.family-effects")) + " 효과를 받고, 처음 " + time("pylon.last-stand.protect") + " 동안 적은 그 가문의 파일런을 부술 수 없습니다. 다시 발동하려면 " + time("pylon.last-stand.cooldown") + "이 지나야 합니다.");
        if (on("pylon.features.upgrade")) add("upgrade", "파일런 강화: " + (text("pylon.upgrade.mode").equals("level") ? "재료를 내고 단계를 차례로 올립니다." : "재료를 내고 강화 트리를 해금합니다.")
                + (text("pylon.upgrade.scope").equals("pylon") ? " 파일런마다 따로 강화하며 부서지면 사라집니다." : " 가문의 모든 파일런에 적용됩니다."));
    }

    // ------------------------------------------------------------ 그 밖의 규칙
    private void chat(boolean game, boolean pylon) {
        section("info", "채팅과 정보");
        String when = on("game.chat.only-during-game") ? "게임 중에는 " : "";
        if (game) switch (text("game.chat.mode").toLowerCase(Locale.ROOT)) {
            case "blocked" -> add("chat", when + "게임 안에서 채팅과 귓속말을 할 수 없습니다." + (on("auth.enabled") && on("family.discord.enabled") ? " 가문의 Discord 채널을 이용하세요." : ""));
            case "family" -> add("chat", when + "채팅은 같은 가문에게만 보입니다.");
            default -> { }
        }
        if (on("gamerules.enabled")) {
            addIf(on("gamerules.rules.reduced-debug-info"), "f3", "F3 화면에 좌표가 나오지 않습니다.");
            addIf(!on("gamerules.rules.show-death-messages"), "death-messages", "누가 죽었는지 전체에게 알리지 않습니다.");
            addIf(!on("gamerules.rules.locator-bar"), "locator", "다른 플레이어의 방향을 알려 주는 위치 표시줄이 없습니다.");
        }
        addIf(pylon, "coordinates", on("pylon.coordinates.game") ? "파일런의 좌표는 가문 구성원에게 보입니다." : "파일런의 좌표는 알려 주지 않습니다.");
        if (on("world.compass.enabled")) add("compass", "나침반은 월드의 " + number(c.getDouble("world.compass.target-x")) + ", " + number(c.getDouble("world.compass.target-z")) + " 지점을 가리킵니다.");
    }

    /** 강화석과 마법가루를 얻는 방법 */
    private void materials() {
        section("materials", "강화석과 마법가루");
        ConfigurationSection mined = c.getConfigurationSection("materials.mining.drops");
        if (on("materials.mining.enabled") && mined != null) for (String id : mined.getKeys(false)) {
            ConfigurationSection chances = mined.getConfigurationSection(id + ".chances");
            if (chances == null) continue;
            Map<String, String> shown = new java.util.LinkedHashMap<>(); // 심층암 광석은 확률이 같으면 한 번만 적음
            for (String ore : chances.getKeys(false)) {
                if (chances.getDouble(ore) <= 0) continue;
                String base = ore.replace("DEEPSLATE_", "");
                if (!base.equals(ore) && chances.getDouble(base) == chances.getDouble(ore)) continue;
                shown.put(ore, item(ore) + " " + number(chances.getDouble(ore)) + "%");
            }
            addIf(!shown.isEmpty(), "mine-" + id, "광물을 캐면 " + josa(item(id), "이", "가") + " " + range(mined, id) + "개 나옵니다: " + String.join(", ", shown.values()) + ". 섬세한 손길로 캐거나 직접 놓은 광물에서는 나오지 않습니다.");
        }
        ConfigurationSection fished = c.getConfigurationSection("materials.fishing.drops");
        if (on("materials.fishing.enabled") && fished != null) for (String id : fished.getKeys(false)) {
            addIf(fished.getDouble(id + ".chance") > 0, "fish-" + id, "낚시에 성공하면 " + number(fished.getDouble(id + ".chance")) + "% 확률로 " + josa(item(id), "이", "가") + " " + range(fished, id) + "개 나옵니다.");
        }
        ConfigurationSection recipes = c.getConfigurationSection("materials.crafting.recipes");
        if (on("materials.crafting.enabled") && recipes != null) for (String id : recipes.getKeys(false)) {
            ConfigurationSection recipe = recipes.getConfigurationSection(id);
            if (recipe == null || !recipe.getBoolean("enabled")) continue;
            Map<String, Integer> need = new java.util.LinkedHashMap<>();
            for (char symbol : String.join("", recipe.getStringList("shape")).toCharArray()) {
                if (symbol == ' ') continue;
                String path = "ingredients." + symbol;
                need.merge(recipe.isList(path) ? recipe.getStringList(path).stream().map(this::item).collect(Collectors.joining("·")) : item(recipe.getString(path, "")), 1, Integer::sum);
            }
            add("craft-" + id, "제작대에서 " + need.entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue() + "개").collect(Collectors.joining(", ")) + "로 " + item(recipe.getString("result", id)) + " " + recipe.getInt("amount") + "개를 만들 수 있습니다.");
        }
        String grindstone = text("materials.dismantle.grindstone");
        if (on("materials.dismantle.enabled") && grindstone.equals("menu")) add("dismantle", "숫돌을 누르면 장비를 분해해 " + josa(item(text("materials.dismantle.result")), "을", "를") + " 얻을 수 있습니다. 숫돌의 원래 기능은 사용할 수 없습니다.");
        else addIf(!grindstone.equals("vanilla"), "grindstone", "숫돌은 사용할 수 없습니다.");
        addIf(on("runes.enabled") && on("runes.engrave.enabled"), "rune", "모루의 강화 창에서 룬 각인 창으로 넘어가 무기, 활, 갑옷에 룬을 새길 수 있습니다. 장비 하나에 룬 하나이며, 새로 새기면 예전 룬은 사라집니다.");
        addIf(on("runes.enabled") && on("runes.upgrade.enabled"), "rune-upgrade", "룬 강화 창에서 재료로 룬의 등급을 올립니다. 실패하면 재료만 사라집니다. 룬은 구조물 상자와 몬스터에게서 드물게 나옵니다.");
    }

    private static String range(ConfigurationSection drops, String id) {
        int min = drops.getInt(id + ".min"), max = drops.getInt(id + ".max");
        return min >= max ? String.valueOf(min) : min + "~" + max;
    }

    private void items() {
        section("items", "금지 아이템과 토템");
        List<String> banned = c.getStringList("item-rules.banned.items");
        if (on("item-rules.banned.enabled") && !banned.isEmpty()) {
            add("banned", (on("item-rules.banned.only-during-game") ? "게임 중에는 " : "") + "다음 아이템을 얻거나 쓸 수 없습니다: " + itemList(banned) + (on("pylon.features.scout") && banned.contains("ELYTRA") ? " (정찰용 겉날개는 제외)" : ""));
        }
        addIf(on("item-rules.totem-cooldown.enabled") && !duration("item-rules.totem-cooldown.duration").isZero(), "totem", (on("item-rules.totem-cooldown.only-during-game") ? "게임 중에는 " : "") + "불사의 토템이 발동하면 "
                + time("item-rules.totem-cooldown.duration") + " 동안 다시 발동하지 않습니다. 그동안에는 들고 있어도 죽습니다.");
    }

    private void world() {
        section("world", "월드와 네더");
        if (on("world.border.enabled")) {
            String size = number(c.getDouble("world.border.size"));
            add("border", "월드의 크기는 " + size + "×" + size + "칸입니다.");
        }
        if (on("gamerules.enabled")) {
            add("inventory", on("gamerules.rules.keep-inventory") ? "죽어도 아이템을 잃지 않습니다." : "죽으면 가진 아이템을 모두 떨어뜨립니다.");
            int sleep = c.getInt("gamerules.rules.players-sleeping-percentage");
            add("sleep", sleep <= 0 ? "한 명만 자도 아침이 됩니다." : sleep > 100 ? "잠을 자도 밤이 지나가지 않습니다." : "접속한 사람의 " + sleep + "%가 자야 아침이 됩니다.");
            addIf(!on("gamerules.rules.spawn-phantoms"), "phantom", "팬텀이 나타나지 않습니다.");
        }
        addIf(on("nether-fire.enabled"), "fire", "네더에서는 화염 저항 효과가 없으면 몸에 불이 붙습니다.");
        addIf(on("warden-drop.enabled"), "warden", "워든을 잡으면 " + percent(Math.min(1, c.getDouble("warden-drop.chance"))) + " 확률로 화염 저항 포션(" + time("warden-drop.duration") + ")을 " + c.getInt("warden-drop.amount") + "개 얻습니다.");
        if (on("structure-loot.enabled")) for (String id : c.getConfigurationSection("structure-loot").getKeys(false)) {
            if (!c.isConfigurationSection("structure-loot." + id)) continue;
            String path = "structure-loot." + id;
            addIf(on(path + ".enabled"), "loot-" + id, "구조물 상자에서 " + percent(c.getDouble(path + ".chance")) + " 확률로 " + josa(item(id), "이", "가") + " " + c.getInt(path + ".min-amount") + "~" + c.getInt(path + ".max-amount")
                    + "개씩 최대 " + c.getInt(path + ".max-stacks") + "묶음 나옵니다.");
        }
    }

    private void end() {
        section("end", "엔드");
        if (on("end-access.enabled")) {
            String open = schedules("end-access.schedules");
            add("open", open.isEmpty() ? "엔드에는 정해진 개방 시간이 없어 관리자가 열어야 들어갈 수 있습니다." : "엔드는 정해진 시간에만 들어갈 수 있습니다: " + open);
            addIf(on("end-access.kick-players-on-close"), "kick", "엔드가 닫히면 안에 있던 사람은 밖으로 이동합니다.");
        }
        addIf(!on("end-city.allow-access"), "city", "중앙섬에서 " + c.getInt("end-city.main-island-radius") + "칸 밖으로 나갈 수 없고, 엔드 시티에도 갈 수 없습니다.");
        add("dragon", "엔더 드래곤의 체력은 " + number(c.getDouble("dragon.health")) + "이고 공격력은 " + number(c.getDouble("dragon.attack-damage")) + "입니다.");
        if (on("dragon.rewards.enabled")) {
            ConfigurationSection rewards = c.getConfigurationSection("dragon.rewards.items");
            addIf(rewards != null && !rewards.getKeys(false).isEmpty(), "rewards", "드래곤을 잡으면 " + (rewards == null ? "" : itemList(List.copyOf(rewards.getKeys(false)))) + " 중에서 무작위로 최대 " + c.getInt("dragon.rewards.max-items") + "개가 주변에 떨어집니다.");
        }
        addIf(!on("dragon.respawn.allowed"), "respawn", "드래곤은 다시 소환할 수 없습니다.");
        addIf(on("end-close.enabled"), "close", "드래곤을 잡으면 " + time("end-close.delay") + " 뒤 엔드가 닫힙니다." + (on("end-close.reopen-on-respawn") && on("dragon.respawn.allowed") ? " 드래곤을 다시 소환하면 열립니다." : ""));
    }

    private void hours() {
        section("hours", "서버 운영 시간");
        if (!text("server-hours.mode").equalsIgnoreCase("schedule")) return;
        String open = schedules("server-hours.schedules");
        addIf(!open.isEmpty(), "open", "서버는 정해진 시간에만 열립니다: " + open);
    }

    private void avatar() {
        section("avatar", "접속 종료 아바타");
        add("body", "접속을 끊으면 그 자리에 잠든 아바타가 남습니다.");
        add("kill", on("avatar.killable") ? "아바타는 공격받아 죽을 수 있고, 죽으면 가진 아이템을 잃습니다. 안전한 곳에서 접속을 끊으세요." : "아바타는 죽지 않습니다.");
        addIf(on("avatar.killable") && on("avatar.environment-damage"), "environment", "아바타는 용암이나 낙하 같은 환경 피해도 받습니다.");
    }

    private void equipment() {
        section("equipment", "강화와 인챈트");
        if (on("enhance.enabled")) {
            int max = enhance.getInt("max-level");
            add("max", "장비는 모루에서 " + max + "강까지 강화할 수 있습니다.");
            ConfigurationSection chances = enhance.getConfigurationSection("chances");
            if (chances != null) for (String level : chances.getKeys(false)) {
                ConfigurationSection chance = chances.getConfigurationSection(level);
                if (chance == null) continue;
                List<String> risk = new ArrayList<>();
                if (chance.getDouble("down") > 0) risk.add("하락 " + number(chance.getDouble("down")) + "%");
                if (chance.getDouble("destroy") > 0) risk.add("파괴 " + number(chance.getDouble("destroy")) + "%");
                boolean onFail = enhance.getString("chance-mode", "on-fail").equalsIgnoreCase("on-fail");
                add("chance-" + level, level + "강: 성공 " + number(chance.getDouble("success")) + "%" + (risk.isEmpty() ? "" : (onFail ? ", 실패하면 " : ", ") + String.join(", ", risk)));
            }
        }
        if (on("enchant.enabled")) {
            add("enchant", "인챈트 테이블에서는 무작위 인챈트를 붙입니다. 슬롯은 " + enchant.getInt("count.initial") + "개로 시작해 최대 " + enchant.getInt("count.max") + "개까지 늘어납니다.");
            addIf(enchant.getBoolean("lock.enabled"), "lock", "마음에 드는 인챈트를 고정하고 나머지만 다시 뽑을 수 있습니다.");
            addIf(enchant.getBoolean("curses.enabled"), "curse", "낮은 확률로 저주가 붙습니다." + (enchant.getBoolean("curses.permanent-lock") ? " 붙은 저주는 없앨 수 없습니다." : ""));
        }
    }

    private void extra() {
        section("extra", "추가 규칙");
        List<String> lines = c.getStringList("rules.extra");
        for (String line : lines) if (!line.isBlank()) add(Integer.toHexString(line.hashCode()), plain(line));
    }
}
