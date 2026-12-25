package io.github.lumpq.darkforest.core.command;

import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** 이름과 바닐라 선택자({@code @a}, {@code @p}, {@code @r}, {@code @s}, {@code @a[distance=..10]})를 모두 받는 플레이어 인자 */
public final class Targets {
    private static final List<String> SELECTORS = List.of("@a", "@p", "@r", "@s");

    private Targets() {}

    /** 접속 중인 플레이어. 한 명 이상 */
    public static Argument<List<Player>> players(String name) {
        return Arguments.custom(name, Targets::resolve).suggests(ctx -> {
            List<String> out = new ArrayList<>(SELECTORS);
            for (Player player : Bukkit.getOnlinePlayers()) if (ctx.player() == null || ctx.player().canSee(player)) out.add(player.getName());
            return out;
        });
    }

    /**
     * 접속하지 않은 사람도 이름으로 지정할 수 있는 인자. 선택자는 접속 중인 플레이어를 찾아 이름으로 바꿉니다.
     *
     * @param nameOf 플레이어의 저장 이름. 없으면 null
     * @param known 자동완성에 보여 줄 이름
     */
    public static Argument<List<String>> names(String name, Function<Player, String> nameOf, Supplier<List<String>> known) {
        return Arguments.<List<String>>custom(name, (sender, input) -> {
            if (!input.startsWith("@")) return List.of(input);
            LinkedHashSet<String> names = new LinkedHashSet<>();
            for (Player player : resolve(sender, input)) {
                String value = nameOf.apply(player);
                if (value != null) names.add(value);
            }
            if (names.isEmpty()) throw new CommandException("등록된 플레이어를 찾을 수 없습니다: " + input);
            return List.copyOf(names);
        }).suggests(ctx -> suggestions(known.get()));
    }

    static List<String> suggestions(List<String> names) {
        List<String> out = new ArrayList<>(SELECTORS);
        out.addAll(names);
        return out;
    }

    /** 한 명만 지정해야 하는 명령어에서 사용 */
    public static String single(List<String> names) {
        if (names.size() != 1) throw new CommandException("한 명만 지정할 수 있습니다. 선택한 플레이어: " + String.join(", ", names));
        return names.getFirst();
    }

    private static List<Player> resolve(CommandSender sender, String input) {
        if (!input.startsWith("@")) {
            Player player = Bukkit.getPlayerExact(input);
            if (player == null || sender instanceof Player viewer && !viewer.canSee(player)) throw new CommandException("접속 중이 아닙니다: " + input);
            return List.of(player);
        }
        List<Entity> found;
        try {
            found = Bukkit.selectEntities(sender, input);
        } catch (IllegalArgumentException e) {
            throw new CommandException("선택자가 올바르지 않습니다: " + input);
        }
        List<Player> players = found.stream().filter(Player.class::isInstance).map(Player.class::cast).toList();
        if (players.isEmpty()) throw new CommandException("선택자에 맞는 플레이어가 없습니다: " + input);
        return players;
    }

    /** 결과 안내에 쓰는 이름. 여러 명이면 인원수 */
    public static String describe(List<Player> players) {
        return players.size() == 1 ? players.getFirst().getName() : players.size() + "명(" + String.join(", ", players.stream().limit(5).map(Player::getName).toList()) + (players.size() > 5 ? " 외" : "") + ")";
    }
}
