package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilySettings;
import io.github.lumpq.darkforest.core.family.FamilyStore;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.PermissionOverride;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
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
        boolean creating = existing == null;
        EnumSet<Permission> deny = familyDenyPermissions();
        EnumSet<Permission> botAllow = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_HISTORY, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
        CompletableFuture<Category> categoryFuture = existing == null
                ? guild.createCategory(categoryName)
                        .addPermissionOverride(guild.getPublicRole(), EnumSet.noneOf(Permission.class), deny)
                        .addPermissionOverride(guild.getSelfMember(), botAllow, EnumSet.noneOf(Permission.class))
                        .submit()
                : CompletableFuture.completedFuture(existing);

        return categoryFuture.thenCompose(category -> {
            List<CompletableFuture<?>> permissions = new ArrayList<>();
            if (creating) {
                for (Role role : guild.getRoles()) {
                    if (role.getId().equals(guild.getPublicRole().getId())) continue;
                    permissions.add(category.upsertPermissionOverride(role).deny(deny).submit());
                }
            } else {
                for (PermissionOverride override : category.getPermissionOverrides()) {
                    if (override.isMemberOverride() || !override.getAllowed().contains(Permission.VIEW_CHANNEL)) continue;
                    Role role = override.getRole();
                    if (role != null) permissions.add(category.upsertPermissionOverride(role).deny(deny).submit());
                }
            }
            permissions.add(category.upsertPermissionOverride(guild.getPublicRole()).deny(deny).submit());
            permissions.add(category.upsertPermissionOverride(guild.getSelfMember()).grant(botAllow).submit());
            List<AuthUser> members = auth.store().all().stream()
                    .filter(user -> family.contains(user.userName()) && !user.discordId().isBlank()).toList();
            Map<String, PermissionOverride> memberOverrides = new HashMap<>();
            for (PermissionOverride override : category.getPermissionOverrides()) {
                if (override.isMemberOverride()) memberOverrides.put(override.getId(), override);
            }
            Set<String> allowedIds = new HashSet<>();
            for (AuthUser user : members) {
                allowedIds.add(user.discordId());
                PermissionOverride existingMemberOverride = memberOverrides.get(user.discordId());
                if (existingMemberOverride != null && hasFamilyMemberAccess(existingMemberOverride.getAllowed())) continue;
                CompletableFuture<Void> permission = guild.retrieveMemberById(user.discordId()).submit()
                        .thenCompose(member -> category.upsertPermissionOverride(member)
                                .grant(familyMemberPermissions()).submit().thenApply(ignored -> (Void) null))
                        .exceptionally(error -> {
                            plugin.getLogger().warning("가문 Discord 권한을 설정하지 못했습니다 (" + user.userName() + "): " + error.getMessage());
                            return null;
                        });
                    permissions.add(permission);
            }
            for (PermissionOverride override : category.getPermissionOverrides()) {
                if (!override.isMemberOverride() || allowedIds.contains(override.getId())) continue;
                if (isFullyDenied(override.getAllowed(), override.getDenied())) continue;
                Member formerMember = override.getMember();
                if (formerMember != null) {
                    permissions.add(category.upsertPermissionOverride(formerMember).deny(deny).submit());
                } else {
                    permissions.add(guild.retrieveMemberById(override.getId()).submit()
                            .thenCompose(member -> category.upsertPermissionOverride(member).deny(deny).submit())
                            .exceptionally(error -> null));
                }
            }
            return CompletableFuture.allOf(permissions.toArray(CompletableFuture[]::new))
                    .thenCompose(ignored -> ensureChannels(guild, category, settings, family)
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
                                                               FamilySettings settings, FamilyData family) {
        String textName = familyChannelName(settings.discordTextChannelFormat(), family.familyName());
        String voiceName = familyChannelName(settings.discordVoiceChannelFormat(), family.familyName());
        CompletableFuture<TextChannel> text = category.getTextChannels().stream()
                .filter(channel -> channel.getId().equals(family.discordTextChannelId())).findFirst()
                .or(() -> category.getTextChannels().stream().filter(channel -> channel.getName().equals(textName)).findFirst())
                .map(CompletableFuture::completedFuture)
                .orElseGet(() -> guild.createTextChannel(textName).setParent(category).submit());
        CompletableFuture<VoiceChannel> voice = category.getVoiceChannels().stream()
                .filter(channel -> channel.getId().equals(family.discordVoiceChannelId())).findFirst()
                .or(() -> category.getVoiceChannels().stream().filter(channel -> channel.getName().equals(voiceName)).findFirst())
                .map(CompletableFuture::completedFuture)
                .orElseGet(() -> guild.createVoiceChannel(voiceName).setParent(category).submit());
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

    private static EnumSet<Permission> familyDenyPermissions() {
        return EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY,
                Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    private static EnumSet<Permission> familyMemberPermissions() {
        return EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY,
                Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    static boolean hasFamilyMemberAccess(Set<Permission> allowed) {
        return allowed.containsAll(familyMemberPermissions());
    }

    static boolean isFullyDenied(Set<Permission> allowed, Set<Permission> denied) {
        return !allowed.contains(Permission.VIEW_CHANNEL) && denied.containsAll(familyDenyPermissions());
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
