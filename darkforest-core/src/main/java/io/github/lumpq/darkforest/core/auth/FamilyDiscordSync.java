package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilySettings;
import io.github.lumpq.darkforest.core.family.FamilyStore;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.IPermissionHolder;
import net.dv8tion.jda.api.entities.PermissionOverride;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.attribute.IPermissionContainer;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.requests.restaction.ChannelAction;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Creates and synchronizes the private Discord spaces for families. */
public final class FamilyDiscordSync {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final AuthService auth;
    private final Supplier<Guild> guildSupplier;
    private final BooleanSupplier closed;
    private final ConcurrentHashMap<String, CompletableFuture<Void>> syncs = new ConcurrentHashMap<>();

    public FamilyDiscordSync(DarkforestImpl darkforest, AuthService auth, Supplier<Guild> guildSupplier, BooleanSupplier closed) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.guildSupplier = guildSupplier;
        this.closed = closed;
    }

    public void sync(FamilyData family, String joinedUserName) {
        FamilySettings settings = FamilySettings.from(plugin.getConfig());
        if (closed.getAsBoolean() || !settings.discordEnabled()) return;
        if (guildSupplier.get() == null) return;
        enqueue(family.familyName(), () -> syncNow(family, joinedUserName));
    }

    private CompletableFuture<Void> syncNow(FamilyData family, String joinedUserName) {
        FamilySettings settings = FamilySettings.from(plugin.getConfig());
        if (closed.getAsBoolean() || !settings.discordEnabled()) return CompletableFuture.completedFuture(null);
        Guild guild = guildSupplier.get();
        if (guild == null) return CompletableFuture.completedFuture(null);

        String categoryName = familyChannelName(settings.discordCategoryFormat(), family.familyName());
        Category existing = existingCategory(guild, family, settings, categoryName);
        return wanted(guild, family).thenCompose(wanted -> {
            // 처음부터 권한을 넣어 만들어, 권한이 없는 상태로 잠깐이라도 보이지 않게 함
            CompletableFuture<Category> ready = existing == null
                    ? grant(guild.createCategory(categoryName), wanted).submit()
                    : apply(guild, existing, wanted, family).thenApply(ignored -> existing);
            return ready.thenCompose(category -> ensureChannels(guild, category, settings, family, wanted)
                    .thenApply(channels -> new SyncedFamily(category, channels)));
        }).thenAccept(synced -> {
            persistChannelIds(family, synced.category(), synced.channels());
            if (joinedUserName == null || joinedUserName.isBlank()) return;
            String message = settings.discordJoinMessage()
                    .replace("{family}", family.familyName()).replace("{username}", joinedUserName);
            if (!message.isBlank()) synced.channels().text().sendMessage(limitText(message)).queue();
        }).exceptionally(error -> {
            plugin.getLogger().warning("가문 Discord 공간을 동기화하지 못했습니다 (" + family.familyName() + "): " + error.getMessage());
            return null;
        });
    }

    /** 카테고리와 채널에 있어야 할 권한 하나 */
    private record Access(IPermissionHolder holder, String name, Set<Permission> allow, Set<Permission> deny) {}

    /** 카테고리와 두 채널에 똑같이 넣을 권한: 모두에게 숨기고, 봇과 서버에 있는 가문 구성원에게만 보임 */
    private CompletableFuture<List<Access>> wanted(Guild guild, FamilyData family) {
        Set<Permission> permissions = familyPermissions();
        List<CompletableFuture<Access>> members = members(family).stream().map(user -> guild.retrieveMemberById(user.discordId()).submit()
                .thenApply(member -> new Access(member, user.userName(), permissions, Set.of()))
                .exceptionally(error -> {
                    plugin.getLogger().warning("가문 구성원을 Discord 서버에서 찾지 못해 권한을 주지 못했습니다 (" + user.userName() + "): " + error.getMessage());
                    return null;
                })).toList();
        return CompletableFuture.allOf(members.toArray(CompletableFuture[]::new)).thenApply(ignored -> {
            List<Access> out = new ArrayList<>();
            out.add(new Access(guild.getPublicRole(), "@everyone", Set.of(), permissions));
            out.add(new Access(guild.getSelfMember(), "봇", permissions, Set.of()));
            for (String id : plugin.getConfig().getStringList("family.discord.viewer-role-ids")) {
                Role role = id.matches("\\d{1,20}") ? guild.getRoleById(id) : null;
                if (role == null) plugin.getLogger().warning("[team.yml] family.discord.viewer-role-ids: 역할을 찾을 수 없습니다: " + id);
                else out.add(new Access(role, role.getName(), permissions, Set.of()));
            }
            members.stream().map(CompletableFuture::join).filter(Objects::nonNull).forEach(out::add);
            return out;
        });
    }

    private List<AuthUser> members(FamilyData family) {
        return auth.store().all().stream().filter(user -> family.contains(user.userName()) && !user.discordId().isBlank()).toList();
    }

    private static <T extends GuildChannel> ChannelAction<T> grant(ChannelAction<T> action, List<Access> wanted) {
        for (Access access : wanted) action = action.addPermissionOverride(access.holder(), access.allow(), access.deny());
        return action;
    }

    /** 이미 있는 카테고리나 채널의 권한을 맞춤. 하나가 실패해도 나머지는 계속함 */
    private CompletableFuture<Void> apply(Guild guild, IPermissionContainer channel, List<Access> wanted, FamilyData family) {
        Set<Permission> permissions = familyPermissions();
        List<CompletableFuture<?>> changes = new ArrayList<>();
        Map<String, PermissionOverride> current = new HashMap<>();
        for (PermissionOverride override : channel.getPermissionOverrides()) current.put(override.getId(), override);
        for (Access access : wanted) {
            PermissionOverride override = current.get(access.holder().getId());
            if (override != null && satisfied(override.getAllowed(), override.getDenied(), access.allow(), access.deny())) continue;
            changes.add(change(channel, access.name(), () -> channel.upsertPermissionOverride(access.holder()).grant(access.allow()).deny(access.deny()).submit()));
        }
        Set<String> keep = new HashSet<>();
        wanted.forEach(access -> keep.add(access.holder().getId()));
        members(family).forEach(user -> keep.add(user.discordId()));
        for (PermissionOverride override : current.values()) {
            if (keep.contains(override.getId())) continue;
            if (override.isRoleOverride()) {
                Role role = override.getRole();
                if (role != null && override.getAllowed().contains(Permission.VIEW_CHANNEL)) {
                    changes.add(change(channel, role.getName(), () -> channel.upsertPermissionOverride(role).deny(permissions).submit()));
                }
            } else if (!isFullyDenied(override.getAllowed(), override.getDenied(), permissions)) { // 가문을 떠난 사람
                changes.add(change(channel, override.getId(), () -> guild.retrieveMemberById(override.getId()).submit()
                        .thenCompose(member -> channel.upsertPermissionOverride(member).deny(permissions).submit())));
            }
        }
        return CompletableFuture.allOf(changes.toArray(CompletableFuture[]::new));
    }

    /** 봇에게 권한이 없으면 JDA가 바로 예외를 던지므로 함께 처리 */
    private CompletableFuture<?> change(IPermissionContainer channel, String target, Supplier<CompletableFuture<?>> action) {
        CompletableFuture<?> result;
        try {
            result = action.get();
        } catch (RuntimeException error) {
            result = CompletableFuture.failedFuture(error);
        }
        return result.handle((ignored, error) -> {
            if (error != null) plugin.getLogger().warning("가문 Discord 권한을 설정하지 못했습니다 (" + channel.getName() + ", " + target + "): " + error.getMessage()
                    + ". 봇에게 '채널 관리'와 '역할 관리' 권한이 있는지 확인하세요.");
            return null;
        });
    }

    /** 가문 텍스트 채널에 알림을 보냄. 채널을 만드는 중이면 그 뒤에 보냄 */
    public void send(FamilyData family, String message) {
        if (closed.getAsBoolean() || message.isBlank()) return;
        enqueue(family.familyName(), () -> {
            Guild guild = guildSupplier.get();
            FamilyData current = darkforest.familyService().store().byName(family.familyName());
            String channelId = (current == null ? family : current).discordTextChannelId();
            TextChannel channel = guild == null || channelId.isBlank() ? null : guild.getTextChannelById(channelId);
            if (channel == null) return CompletableFuture.completedFuture(null);
            return channel.sendMessage(limitText(message)).submit().thenApply(sent -> (Void) null).exceptionally(error -> {
                plugin.getLogger().warning("가문 채널에 알림을 보내지 못했습니다 (" + family.familyName() + "): " + error.getMessage());
                return null;
            });
        });
    }

    public void remove(FamilyData family) {
        enqueue(family.familyName(), () -> removeNow(family));
    }

    private CompletableFuture<Void> removeNow(FamilyData family) {
        Guild guild = guildSupplier.get();
        if (guild == null) return CompletableFuture.completedFuture(null);
        FamilySettings settings = FamilySettings.from(plugin.getConfig());
        Category category = family.discordCategoryId().isBlank()
                ? null : guild.getCategoryById(family.discordCategoryId());
        if (category == null) {
            String legacyName = legacyChannelName(settings.discordCategoryFormat(), family.familyName());
            String currentName = familyChannelName(settings.discordCategoryFormat(), family.familyName());
            category = guild.getCategoriesByName(currentName, true).stream().findFirst().orElse(null);
            if (category == null && legacyCategoryNameIsUnique(family, settings)) {
                category = guild.getCategoriesByName(legacyName, true).stream().findFirst().orElse(null);
            }
        }
        if (category == null) return CompletableFuture.completedFuture(null);
        Category targetCategory = category;

        List<CompletableFuture<?>> deletions = new ArrayList<>();
        for (TextChannel channel : targetCategory.getTextChannels()) {
            deletions.add(channel.delete().submit());
        }
        for (VoiceChannel channel : targetCategory.getVoiceChannels()) {
            deletions.add(channel.delete().submit());
        }
        return CompletableFuture.allOf(deletions.toArray(CompletableFuture[]::new))
                .thenCompose(ignored -> targetCategory.delete().submit())
                .exceptionally(error -> {
                    plugin.getLogger().warning("가문 Discord 공간을 삭제하지 못했습니다 (" + family.familyName() + "): " + error.getMessage());
                    return null;
                });
    }

    private CompletableFuture<FamilyChannels> ensureChannels(Guild guild, Category category,
                                                               FamilySettings settings, FamilyData family, List<Access> wanted) {
        String textName = familyChannelName(settings.discordTextChannelFormat(), family.familyName());
        String voiceName = familyChannelName(settings.discordVoiceChannelFormat(), family.familyName());
        CompletableFuture<TextChannel> text = category.getTextChannels().stream()
                .filter(channel -> channel.getId().equals(family.discordTextChannelId())).findFirst()
                .or(() -> category.getTextChannels().stream().filter(channel -> channel.getName().equals(textName)).findFirst())
                .map(channel -> apply(guild, channel, wanted, family).thenApply(ignored -> channel))
                .orElseGet(() -> grant(guild.createTextChannel(textName).setParent(category), wanted).submit());
        CompletableFuture<VoiceChannel> voice = category.getVoiceChannels().stream()
                .filter(channel -> channel.getId().equals(family.discordVoiceChannelId())).findFirst()
                .or(() -> category.getVoiceChannels().stream().filter(channel -> channel.getName().equals(voiceName)).findFirst())
                .map(channel -> apply(guild, channel, wanted, family).thenApply(ignored -> channel))
                .orElseGet(() -> grant(guild.createVoiceChannel(voiceName).setParent(category), wanted).submit());
        return text.thenCombine(voice, FamilyChannels::new);
    }

    private Category existingCategory(Guild guild, FamilyData family, FamilySettings settings, String categoryName) {
        if (!family.discordCategoryId().isBlank()) {
            Category byId = guild.getCategoryById(family.discordCategoryId());
            if (byId != null) return byId;
        }
        Category current = guild.getCategoriesByName(categoryName, true).stream().findFirst().orElse(null);
        if (current != null) return current;
        String legacyName = legacyChannelName(settings.discordCategoryFormat(), family.familyName());
        return legacyCategoryNameIsUnique(family, settings)
                ? guild.getCategoriesByName(legacyName, true).stream().findFirst().orElse(null) : null;
    }

    private boolean legacyCategoryNameIsUnique(FamilyData family, FamilySettings settings) {
        if (darkforest.familyService() == null) return true;
        String legacyName = legacyChannelName(settings.discordCategoryFormat(), family.familyName());
        return darkforest.familyService().store().all().stream()
                .filter(other -> !other.familyName().equalsIgnoreCase(family.familyName()))
                .noneMatch(other -> legacyChannelName(settings.discordCategoryFormat(), other.familyName())
                        .equals(legacyName));
    }

    private void persistChannelIds(FamilyData family, Category category, FamilyChannels channels) {
        if (darkforest.familyService() == null) return;
        FamilyStore store = darkforest.familyService().store();
        synchronized (store) {
            FamilyData current = store.byName(family.familyName());
            if (current == null) return;
            FamilyData updated = current.withDiscordChannels(category.getId(), channels.text().getId(), channels.voice().getId());
            if (updated.equals(current)) return;
            try {
                store.save(updated);
            } catch (IOException exception) {
                plugin.getLogger().warning("가문 Discord 채널 ID를 저장하지 못했습니다 (" + family.familyName() + "): " + exception.getMessage());
            }
        }
    }

    private record FamilyChannels(TextChannel text, VoiceChannel voice) {}
    private record SyncedFamily(Category category, FamilyChannels channels) {}

    private void enqueue(String familyName, Supplier<CompletableFuture<Void>> action) {
        String key = familyName.toLowerCase(Locale.ROOT);
        syncs.compute(key, (ignored, previous) -> {
            CompletableFuture<Void> before = previous == null ? CompletableFuture.completedFuture(null)
                    : previous.handle((result, error) -> null);
            CompletableFuture<Void> current = before.thenComposeAsync(result -> action.get());
            current.whenComplete((result, error) -> syncs.remove(key, current));
            return current;
        });
    }

    /** 가문에게만 주고 다른 사람에게는 막는 권한 */
    private static EnumSet<Permission> defaultPermissions() {
        return EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY,
                Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    static boolean satisfied(Set<Permission> allowed, Set<Permission> denied, Set<Permission> allow, Set<Permission> deny) {
        return allowed.containsAll(allow) && denied.containsAll(deny);
    }

    static boolean hasFamilyMemberAccess(Set<Permission> allowed) { return satisfied(allowed, Set.of(), defaultPermissions(), Set.of()); }

    static boolean isFullyDenied(Set<Permission> allowed, Set<Permission> denied) { return isFullyDenied(allowed, denied, defaultPermissions()); }

    static boolean isFullyDenied(Set<Permission> allowed, Set<Permission> denied, Set<Permission> wanted) {
        return !allowed.contains(Permission.VIEW_CHANNEL) && denied.containsAll(wanted);
    }

    /** @param unknown 알 수 없는 이름을 받을 곳 */
    static EnumSet<Permission> parsePermissions(List<String> names, java.util.function.Consumer<String> unknown) {
        EnumSet<Permission> out = EnumSet.of(Permission.VIEW_CHANNEL);
        for (String name : names) {
            try {
                out.add(Permission.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                unknown.accept(name);
            }
        }
        return out;
    }

    /** team.yml 의 family.discord.permissions */
    private EnumSet<Permission> familyPermissions() {
        List<String> names = plugin.getConfig().getStringList("family.discord.permissions");
        return names.isEmpty() ? defaultPermissions() : parsePermissions(names, name -> plugin.getLogger().warning("[team.yml] family.discord.permissions: 알 수 없는 권한 " + name));
    }

    static String familyChannelName(String template, String familyName) {
        String normalizedTemplate = legacyChannelName(template, familyName);
        String suffix = "-" + familyName.toLowerCase(Locale.ROOT);
        int maxTemplateLength = 100 - suffix.length();
        String prefix = normalizedTemplate.length() > maxTemplateLength
                ? normalizedTemplate.substring(0, maxTemplateLength).replaceAll("-$", "") : normalizedTemplate;
        return (prefix.isBlank() ? "가문" : prefix) + suffix;
    }

    private static String legacyChannelName(String template, String familyName) {
        String value = (template == null ? "{family}" : template).replace("{family}", familyName)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_-]+", "-")
                .replaceAll("-{2,}", "-").replaceAll("^-|-$", "");
        return limitName(value.isBlank() ? familyName : value);
    }

    private static String limitName(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) return "가문";
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private static String limitText(String value) {
        if (value == null) return "";
        return value.length() > 2000 ? value.substring(0, 2000) : value;
    }
}
