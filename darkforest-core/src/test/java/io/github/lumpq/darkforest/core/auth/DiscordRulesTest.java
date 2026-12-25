package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.auth.DiscordRules.Card;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/** 실제 Discord 대신 메모리에 메시지를 두는 채널로 순서와 중복을 확인합니다. */
class DiscordRulesTest {
    private final Map<String, String> messages = new LinkedHashMap<>();
    private final List<TextChannel> channels = new ArrayList<>();
    private int created;
    private int next = 100;
    private boolean failPatch;

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, java.util.function.BiFunction<String, Object[], Object> answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals("toString")) return type.getSimpleName();
            if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            if (method.getName().equals("equals")) return proxy == args[0];
            Object value = answer.apply(method.getName(), args == null ? new Object[0] : args);
            if (value != null) return value;
            return method.getReturnType().isInstance(proxy) ? proxy : method.getReturnType().isInterface() ? fake(method.getReturnType(), (name, ignored) -> null) : null;
        });
    }

    /** submit이나 queue를 부를 때만 실제로 실행 */
    private static <T> T action(Class<T> type, java.util.function.Supplier<CompletableFuture<?>> run) {
        return fake(type, (name, args) -> {
            if (name.equals("submit")) return run.get();
            if (name.equals("queue")) run.get();
            return null;
        });
    }

    private static String text(Collection<MessageEmbed> embeds) { return embeds.stream().map(embed -> embed.getTitle() + "|" + embed.getDescription()).reduce("", (a, b) -> a + b + "\n"); }

    @SuppressWarnings("unchecked")
    private TextChannel channel(String id, String name) {
        return fake(TextChannel.class, (method, args) -> switch (method) {
            case "getId" -> id;
            case "getName" -> name;
            case "sendMessageEmbeds" -> action(net.dv8tion.jda.api.requests.restaction.MessageCreateAction.class, () -> {
                String body = text((Collection<MessageEmbed>) args[0]);
                if (failPatch && body.contains("패치")) return CompletableFuture.failedFuture(new IllegalStateException("실패"));
                String message = String.valueOf(next++);
                messages.put(message, body);
                return CompletableFuture.completedFuture(fake(Message.class, (get, ignored) -> get.equals("getId") ? message : null));
            });
            case "editMessageEmbedsById" -> action(net.dv8tion.jda.api.requests.restaction.MessageEditAction.class, () -> {
                if (messages.replace((String) args[0], text((Collection<MessageEmbed>) args[1])) == null) return CompletableFuture.failedFuture(new IllegalStateException("Unknown Message"));
                return CompletableFuture.completedFuture(null);
            });
            case "deleteMessageById" -> action(net.dv8tion.jda.api.requests.restaction.AuditableRestAction.class, () -> CompletableFuture.completedFuture(messages.remove((String) args[0])));
            default -> null;
        });
    }

    private final Guild guild = fake(Guild.class, (method, args) -> switch (method) {
        case "getTextChannelsByName" -> channels.stream().filter(channel -> channel.getName().equals(args[0])).toList();
        case "getChannelById" -> {
            Object found = channels.stream().filter(channel -> channel.getId().equals(args[1])).findFirst().orElse(null);
            yield found == null ? null : found;
        }
        case "createTextChannel" -> action(net.dv8tion.jda.api.requests.restaction.ChannelAction.class, () -> {
            created++;
            channels.add(channel("1", (String) args[0]));
            return CompletableFuture.completedFuture(channels.getLast());
        });
        default -> null;
    });

    private DiscordRules.Posted publish(String last, List<String> ids, String rule, String patch) {
        return DiscordRules.publish(guild, new DiscordRules.Post("", "규칙", true, last, ids, List.of(new Card("규칙", rule, 1)), patch == null ? List.of() : List.of(new Card("패치", patch, 1)))).join();
    }

    @Test
    void createsChannelOnceThenEditsAndPostsPatchBelow() {
        var first = publish("", List.of(), "가", null);
        assertEquals(1, created);
        assertEquals(List.of("규칙|가\n"), List.copyOf(messages.values()));
        var second = publish(first.channelId(), first.messages(), "나", "가 → 나");
        assertEquals(1, created);
        assertEquals(first.messages(), second.messages(), "규칙 글은 하나를 고쳐 씀");
        assertEquals(List.of("규칙|나\n", "패치|가 → 나\n"), List.copyOf(messages.values()));
    }

    @Test
    void repostsWhenSomeoneDeletedTheRules() {
        var first = publish("", List.of(), "가", null);
        messages.clear();
        var second = publish(first.channelId(), first.messages(), "가", null);
        assertNotEquals(first.messages(), second.messages());
        assertEquals(List.of("규칙|가\n"), List.copyOf(messages.values()));
    }

    @Test
    void keepsMessageIdsWhenOnlyPatchFails() {
        var first = publish("", List.of(), "가", null);
        failPatch = true;
        var second = publish(first.channelId(), first.messages(), "나", "가 → 나");
        assertEquals("실패", second.patchError());
        assertEquals(first.messages(), second.messages());
        assertEquals(1, messages.size());
    }

    private int visible = 0;

    /** 이름이 같은 공개 채널에는 관리자 기록을 보내지 않고, 비공개 채널은 한 번만 만듦 */
    @Test
    void adminChannelIsNeverPublic() {
        var config = new org.bukkit.configuration.file.YamlConfiguration();
        var role = fake(net.dv8tion.jda.api.entities.Role.class, (method, args) -> method.equals("hasPermission") ? visible == 1 : null);
        List<String> sent = new ArrayList<>();
        List<TextChannel> found = new ArrayList<>();
        TextChannel channel = fake(TextChannel.class, (method, args) -> method.equals("getId") ? "5" : method.equals("sendMessage") ? action(net.dv8tion.jda.api.requests.restaction.MessageCreateAction.class, () -> {
            sent.add(String.valueOf(args[0]));
            return CompletableFuture.completedFuture(null);
        }) : null);
        Guild server = fake(Guild.class, (method, args) -> switch (method) {
            case "getPublicRole" -> role;
            case "getTextChannelsByName" -> List.copyOf(found);
            case "createTextChannel" -> action(net.dv8tion.jda.api.requests.restaction.ChannelAction.class, () -> {
                created++;
                found.add(channel);
                return CompletableFuture.completedFuture(channel);
            });
            default -> null;
        });
        DiscordAdminChannel admin = new DiscordAdminChannel(List.of());
        admin.send(server, config, "하나").join();
        admin.send(server, config, "둘").join();
        assertEquals(1, created);
        assertEquals(List.of("하나", "둘"), sent);
        visible = 1;
        assertThrows(java.util.concurrent.CompletionException.class, () -> admin.send(server, config, "비밀").join());
        assertEquals(2, sent.size());
    }

    @Test
    void splitsLongRulesWithinDiscordLimits() {
        String line = "규".repeat(150);
        String text = String.join("\n", java.util.Collections.nCopies(100, line));
        var pages = DiscordRules.pages(List.of(new Card("긴 규칙", text, 1), new Card("짧은 규칙", "끝", 1)));
        assertTrue(pages.size() >= 3);
        int lines = 0;
        for (List<MessageEmbed> page : pages) {
            assertTrue(page.size() <= 10 && page.stream().mapToInt(MessageEmbed::getLength).sum() <= MessageEmbed.EMBED_MAX_LENGTH_BOT);
            for (MessageEmbed embed : page) lines += embed.getDescription().split("\n").length;
        }
        assertEquals(101, lines);
    }
}
