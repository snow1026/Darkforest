package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 관리자 화면의 공통 창: 버튼 화면, 여러 쪽 목록, 확인 창, 표지판 입력 */
final class AdminWindow {
    static final String PERMISSION = Access.VIEW;
    static final int PAGE = 45;
    private static final String FRAME = "button";

    /** @param permission 누르는 데 필요한 권한. 없으면 눌러도 안내만 나옴 */
    record Button(SnowItem icon, Consumer<GuiClick> click, String permission) {
        Button(SnowItem icon, Consumer<GuiClick> click) { this(icon, click, Access.VIEW); }
        Button needs(String permission) { return new Button(icon, click, permission); }
    }

    final DarkforestImpl darkforest;

    AdminWindow(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    // ------------------------------------------------------------ 아이템
    /** @param texture 리소스팩을 적용한 사람에게 보일 모양. item/admin_ 뒤의 이름이며 null이면 material 그대로 */
    SnowItem icon(Player player, Material material, String texture, String name, String... lore) {
        SnowItem item = SnowItem.of(material).name(name).hideAll();
        if (lore.length > 0) item.lore(lore);
        if (texture != null && darkforest.textures().visibleTo(player)) item.texture(ItemTexture.fromId("darkforest:item/admin_" + texture));
        return item;
    }

    // ------------------------------------------------------------ 창
    private void show(Player player, String design, int rows, String title, Map<Integer, Button> buttons, boolean framed, int fillerFrom) {
        String board = darkforest.textures().title(player, "gui/" + design, rows, framed ? buttons.keySet() : buttons.keySet().stream().filter(slot -> fillerFrom > 0 && slot >= fillerFrom).toList(), FRAME, title);
        SnowGui gui = SnowGui.of(darkforest.plugin(), board == null ? "<dark_blue>" + title : board).rows(rows).lockPlayerInventory().clickCooldown(3);
        if (board == null) for (int slot = fillerFrom; slot < rows * 9; slot++) {
            if (!buttons.containsKey(slot)) gui.set(slot, SnowItem.of(Material.BLACK_STAINED_GLASS_PANE).name(" ").hideTooltip());
        }
        buttons.forEach((slot, button) -> gui.set(slot, button.icon(), click -> {
            if (!click.player().hasPermission(PERMISSION)) click.close();
            else if (!click.player().hasPermission(button.permission())) Reply.fail(click.player(), "권한이 없습니다. 필요한 권한: " + button.permission());
            else button.click().accept(click);
        }));
        gui.open(player);
    }

    /** 테두리가 붙으면 격자처럼 보이므로 버튼마다의 테두리는 그리지 않음 */
    void buttons(Player player, String title, Map<Integer, Button> buttons) { show(player, "admin_main", 4, title, buttons, false, 0); }

    /**
     * @param extras 맨 아래 줄에 더 넣을 버튼
     * @param page 0부터 시작하는 쪽
     * @param go 다른 쪽을 여는 동작
     */
    void list(Player player, String title, List<Button> entries, int page, IntConsumer go, Consumer<Player> back, Map<Integer, Button> extras) {
        int pages = Math.max(1, (entries.size() + PAGE - 1) / PAGE);
        int shown = Math.clamp(page, 0, pages - 1);
        Map<Integer, Button> buttons = new LinkedHashMap<>();
        for (int i = 0; i < PAGE && shown * PAGE + i < entries.size(); i++) buttons.put(i, entries.get(shown * PAGE + i));
        buttons.put(45, new Button(icon(player, Material.ARROW, "back", "<gray>← 돌아가기"), click -> later(click.player(), back)));
        if (shown > 0) buttons.put(48, new Button(icon(player, Material.SPECTRAL_ARROW, "previous", "<white>이전 쪽", "<gray>" + shown + "/" + pages), click -> later(click.player(), ignored -> go.accept(shown - 1))));
        if (shown < pages - 1) buttons.put(50, new Button(icon(player, Material.SPECTRAL_ARROW, "next", "<white>다음 쪽", "<gray>" + (shown + 2) + "/" + pages), click -> later(click.player(), ignored -> go.accept(shown + 1))));
        buttons.putAll(extras);
        show(player, "admin_list", 6, title, buttons, false, PAGE);
    }

    void confirm(Player player, String title, List<String> description, Consumer<Player> yes, Consumer<Player> no) {
        Map<Integer, Button> buttons = new LinkedHashMap<>();
        buttons.put(11, new Button(icon(player, Material.LIME_CONCRETE, "yes", "<green>확인"), click -> {
            log(click.player(), title + (description.isEmpty() ? "" : ": " + Mini.plain(description.getFirst())));
            later(click.player(), yes);
        }));
        buttons.put(13, new Button(icon(player, Material.PAPER, "text", "<yellow>" + Mini.escape(title), description.stream().map(line -> "<gray>" + line).toArray(String[]::new)), click -> { }));
        buttons.put(15, new Button(icon(player, Material.RED_CONCRETE, "no", "<red>취소"), click -> later(click.player(), no)));
        show(player, "admin_confirm", 3, Mini.escape(title), buttons, true, 0);
    }

    /** 관리자 기록에 남김 */
    void log(Player admin, String text) { darkforest.audit().add(AuditLog.Type.SCREEN, admin, text); }

    /** 클릭 이벤트가 끝난 다음 틱에 실행 */
    void later(Player player, Consumer<Player> action) { Scheduler.runEntity(darkforest.plugin(), player, () -> action.accept(player)); }

    // ------------------------------------------------------------ 입력
    /** 첫 줄에 짧은 값을 입력받음. 나머지 줄은 안내 */
    void input(Player player, String current, String hint, Consumer<String> done) {
        sign(player, List.of(current, "^^^^^^^^^^^^", cut(hint), "입력 후 완료"), lines -> done.accept(lines.getFirst().strip()));
    }

    /** 표지판 네 줄을 모두 사용. 줄을 이어 한 문장으로 받음 */
    void sign(Player player, List<String> lines, Consumer<List<String>> done) {
        List<String> four = new ArrayList<>(lines.subList(0, Math.min(SignText.LINES, lines.size())));
        while (four.size() < SignText.LINES) four.add("");
        player.closeInventory();
        later(player, viewer -> {
            boolean opened = darkforest.platform().signInput(darkforest.plugin(), viewer, four, result -> later(viewer, ignored -> { if (viewer.hasPermission(PERMISSION)) done.accept(result); }));
            if (!opened) Reply.fail(viewer, "머리 위가 막혀 있어 표지판을 열 수 없습니다. 넓은 곳에서 다시 시도하세요.");
        });
    }

    private static String cut(String text) { return SignText.lines(text).stream().findFirst().orElse(""); }
}
