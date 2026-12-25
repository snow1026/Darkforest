package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** 규칙 채널을 찾거나 만들고, 봇이 전에 올린 규칙을 고친 뒤 패치 내용을 새 메시지로 올립니다. */
public final class DiscordRules {
    private static final int TEXT = 3800;
    private static final int MESSAGE = 5600;

    public record Card(String title, String text, int color) {}

    /**
     * @param channelId 설정한 채널. 비어 있으면 전에 쓴 채널, 이름이 같은 채널 순서로 찾음
     * @param lastChannel 전에 쓴 채널
     * @param messages 전에 올린 규칙 메시지
     * @param patch 패치 내용. 비어 있으면 올리지 않음
     */
    public record Post(String channelId, String channelName, boolean create, String lastChannel, List<String> messages, List<Card> rules, List<Card> patch) {}

    /** @param patchError 규칙은 올렸지만 패치 내용을 올리지 못했을 때의 이유. 아니면 null */
    public record Posted(String channelId, String channelName, List<String> messages, String patchError) {}

    private DiscordRules() {}

    static CompletableFuture<Posted> publish(Guild guild, Post post) {
        return channel(guild, post).thenCompose(channel -> {
            boolean same = channel.getId().equals(post.lastChannel());
            GuildMessageChannel old = same || post.lastChannel().isBlank() ? null : guild.getChannelById(GuildMessageChannel.class, post.lastChannel());
            if (old != null) delete(old, post.messages()); // 채널을 옮기면 예전 규칙은 지움
            return write(channel, same ? post.messages() : List.of(), pages(post.rules())).thenCompose(ids ->
                    send(channel, pages(post.patch())).handle((sent, error) -> new Posted(channel.getId(), channel.getName(), ids, error == null ? null : reason(error))));
        });
    }

    public static String reason(Throwable error) {
        Throwable cause = error;
        while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) cause = cause.getCause();
        return cause instanceof net.dv8tion.jda.api.exceptions.PermissionException permission ? "봇에게 " + permission.getPermission().getName() + " 권한이 필요합니다." : String.valueOf(cause.getMessage());
    }

    private static CompletableFuture<GuildMessageChannel> channel(Guild guild, Post post) {
        if (!post.channelId().isBlank()) {
            GuildMessageChannel found = post.channelId().matches("\\d+") ? guild.getChannelById(GuildMessageChannel.class, post.channelId()) : null;
            return found != null ? CompletableFuture.completedFuture(found) : CompletableFuture.failedFuture(new IllegalStateException("team.yml 의 rules.discord.channel-id 에 적은 채널을 찾을 수 없습니다."));
        }
        GuildMessageChannel last = post.lastChannel().isBlank() ? null : guild.getChannelById(GuildMessageChannel.class, post.lastChannel());
        if (last != null) return CompletableFuture.completedFuture(last);
        var named = guild.getTextChannelsByName(post.channelName(), true);
        if (!named.isEmpty()) return CompletableFuture.completedFuture(named.getFirst());
        if (!post.create()) return CompletableFuture.failedFuture(new IllegalStateException("'" + post.channelName() + "' 채널이 없습니다."));
        // 모두 읽을 수 있고 봇만 쓸 수 있는 채널
        return CompletableFuture.completedFuture(guild).thenCompose(target -> target.createTextChannel(post.channelName())
                .addPermissionOverride(target.getPublicRole(), EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_HISTORY), EnumSet.of(Permission.MESSAGE_SEND))
                .addPermissionOverride(target.getSelfMember(), EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_HISTORY), EnumSet.noneOf(Permission.class))
                .submit().thenApply(Function.identity()));
    }

    /** 메시지 수가 같으면 고치고, 다르거나 지워진 것이 있으면 규칙이 한곳에 모이도록 새로 올림 */
    private static CompletableFuture<List<String>> write(GuildMessageChannel channel, List<String> ids, List<List<MessageEmbed>> pages) {
        if (ids.size() != pages.size()) return again(channel, ids, pages);
        CompletableFuture<?> edits = CompletableFuture.completedFuture(null);
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            List<MessageEmbed> page = pages.get(i);
            edits = edits.thenCompose(ignored -> channel.editMessageEmbedsById(id, page).submit());
        }
        return edits.handle((ignored, error) -> error).thenCompose(error -> error == null ? CompletableFuture.completedFuture(ids) : again(channel, ids, pages));
    }

    private static CompletableFuture<List<String>> again(GuildMessageChannel channel, List<String> old, List<List<MessageEmbed>> pages) {
        return send(channel, pages).thenApply(ids -> {
            delete(channel, old);
            return ids;
        });
    }

    private static CompletableFuture<List<String>> send(GuildMessageChannel channel, List<List<MessageEmbed>> pages) {
        CompletableFuture<List<String>> all = CompletableFuture.completedFuture(new ArrayList<>());
        for (List<MessageEmbed> page : pages) {
            all = all.thenCompose(ids -> channel.sendMessageEmbeds(page).setAllowedMentions(List.<Message.MentionType>of()).submit().thenApply(sent -> {
                ids.add(sent.getId());
                return ids;
            }));
        }
        return all;
    }

    private static void delete(GuildMessageChannel channel, List<String> ids) {
        for (String id : ids) channel.deleteMessageById(id).queue(done -> { }, error -> { });
    }

    // ------------------------------------------------------------ Discord의 길이 제한에 맞춰 나누기
    static List<List<MessageEmbed>> pages(List<Card> cards) {
        List<List<MessageEmbed>> pages = new ArrayList<>();
        int size = 0;
        for (Card card : cards) for (Card part : split(card)) {
            int length = part.title().length() + part.text().length();
            if (pages.isEmpty() || size + length > MESSAGE || pages.getLast().size() == Message.MAX_EMBED_COUNT) {
                pages.add(new ArrayList<>());
                size = 0;
            }
            size += length;
            pages.getLast().add(new EmbedBuilder().setTitle(part.title().isBlank() ? null : part.title()).setDescription(part.text()).setColor(part.color()).build());
        }
        return pages;
    }

    /** 긴 글은 줄 단위로 나눔 */
    static List<Card> split(Card card) {
        List<Card> out = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (String line : card.text().split("\n")) {
            String safe = line.length() > TEXT ? line.substring(0, TEXT) : line;
            if (!text.isEmpty() && text.length() + safe.length() + 1 > TEXT) {
                out.add(new Card(out.isEmpty() ? card.title() : "", text.toString(), card.color()));
                text.setLength(0);
            }
            if (!text.isEmpty()) text.append('\n');
            text.append(safe);
        }
        if (!text.toString().isBlank()) out.add(new Card(out.isEmpty() ? card.title() : "", text.toString(), card.color()));
        return out;
    }
}
