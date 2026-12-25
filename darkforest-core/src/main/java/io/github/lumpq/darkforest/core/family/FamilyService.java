package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthService;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.platform.Skin;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.family.event.FamilyChangeEvent;
import io.github.lumpq.darkforest.family.event.FamilyMergeEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

/** 인증 사용자와 연결된 가문의 관리와 이름 표시 */
public final class FamilyService {
    public record Result(boolean ok, String message) {
        private static Result ok(String message) { return new Result(true, message); }
        private static Result fail(String message) { return new Result(false, message); }
    }

    private final JavaPlugin plugin;
    private final AuthService auth;
    private final FamilyStore store;
    private final KnownPlayers players;
    private final List<FamilyHook> hooks = new CopyOnWriteArrayList<>();
    private volatile boolean netherWarned;

    private final DarkforestImpl darkforest;

    public FamilyService(DarkforestImpl darkforest, AuthService auth) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.store = new FamilyStore(plugin.getDataFolder(), plugin.getLogger());
        this.players = new KnownPlayers(plugin, darkforest.platform());
    }

    public void load() {
        store.load();
        players.load();
    }

    public FamilyStore store() {
        return store;
    }

    public boolean enabled() {
        return familySettings().enabled();
    }

    /** 인증과 연결되어 등록 이름과 Discord를 쓰는지. 인증을 끄면 마인크래프트 이름으로만 동작함 */
    public boolean linked() {
        return auth.settings() != null && auth.settings().enabled();
    }

    public KnownPlayers players() { return players; }

    public void hook(FamilyHook hook) { hooks.add(hook); }

    /** 등록되지 않았거나 접속한 적이 없으면 null */
    public Identity identity(UUID id) {
        if (!linked()) return players.byUuid(id);
        AuthUser user = auth.store().byUuid(id);
        return user == null ? null : identity(user);
    }

    public Identity identity(String name) {
        if (name == null) return null;
        if (!linked()) return players.byName(name);
        AuthUser user = auth.store().byName(name);
        return user == null ? null : identity(user);
    }

    private static Identity identity(AuthUser user) {
        return new Identity(user.uniqueId(), user.userName(), user.minecraftName());
    }

    public List<Identity> identities() {
        return linked() ? auth.store().all().stream().map(FamilyService::identity).toList() : players.all();
    }

    /** 플레이어의 가문. 없으면 null */
    public FamilyData familyOf(UUID id) {
        if (!enabled()) return null;
        Identity identity = identity(id);
        return identity == null ? null : store.containing(identity.name());
    }

    public boolean isLeader(UUID id) {
        Identity identity = enabled() ? identity(id) : null;
        FamilyData family = identity == null ? null : store.containing(identity.name());
        return family != null && family.isLeader(identity.name());
    }

    public List<Player> online(FamilyData family) {
        List<Player> online = new ArrayList<>();
        for (String name : family.participants()) {
            Identity identity = identity(name);
            Player player = identity == null ? null : Bukkit.getPlayer(identity.uniqueId());
            if (player != null) online.add(player);
        }
        return online;
    }

    public boolean requiresMembership() {
        return enabled() && familySettings().requireMembership();
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean separateNetherEnabled() {
        if (!enabled() || !familySettings().separateNether()) return false;
        if (DarkforestImpl.get().platform().canCreateWorlds()) return true;
        if (!netherWarned) {
            netherWarned = true;
            plugin.getLogger().warning("Folia는 실행 중에 월드를 만들 수 없어 가문별 네더를 사용하지 않습니다. 모두 공용 네더로 이동합니다.");
        }
        return false;
    }

    public Result create(String familyName, String leaderName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        if (!FamilyStore.isValidName(familyName)) return Result.fail("가문 이름은 한글/영문/숫자/밑줄/하이픈 1~32자로 입력하세요.");
        Identity leader = leaderName == null || leaderName.isBlank() ? null : registeredUser(leaderName);
        if (leaderName != null && !leaderName.isBlank() && leader == null) return unknownUser(leaderName);
        FamilyData created;
        synchronized (store) {
            if (store.byName(familyName) != null) return Result.fail("이미 존재하는 가문입니다.");
            if (leader != null && store.containing(leader.name()) != null) return Result.fail("해당 사용자는 이미 다른 가문에 소속되어 있습니다.");
            created = familySettings().newFamily(familyName, leader == null ? null : leader.name());
            try {
                store.create(created);
            } catch (IOException e) {
                return Result.fail(errorMessage(e));
            }
        }
        changed(created, FamilyChangeEvent.Type.CREATED);
        syncDiscord(created, leader == null ? null : leader.name());
        refreshOnlineNames();
        return Result.ok("가문 " + familyName + "을(를) 생성했습니다."
                + (leader == null ? "" : " 리더: " + leader.name()));
    }

    public Result remove(String familyName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        try {
            FamilyData deleted = store.delete(familyName);
            if (deleted == null) return Result.fail("가문을 찾을 수 없습니다.");
            changed(deleted, FamilyChangeEvent.Type.REMOVED);
            auth.removeFamilyDiscord(deleted);
            hooks.forEach(hook -> hook.removed(deleted));
            refreshOnlineNames();
            return Result.ok("가문 " + deleted.familyName() + "을(를) 삭제했습니다.");
        } catch (IOException e) {
            return Result.fail(errorMessage(e));
        }
    }

    public Result addMember(String familyName, String memberName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        Identity user = registeredUser(memberName);
        if (user == null) return unknownUser(memberName);
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            if (family.leader() != null && family.leader().equalsIgnoreCase(user.name())) {
                List<String> members = new ArrayList<>(family.members());
                members.add(user.name());
                return save(family.withLeadership(null, members), "리더 " + user.name() + "을(를) 멤버로 강등했습니다.");
            }
            if (family.contains(user.name())) return Result.fail("이미 해당 가문의 멤버입니다.");
            FamilyData other = store.containing(user.name());
            if (other != null) return Result.fail("해당 사용자는 이미 " + other.familyName() + " 가문에 소속되어 있습니다.");
            if (!hasCapacity(family, family.participantCount() + 1)) return Result.fail("가문 최대 인원에 도달했습니다.");
            List<String> members = new ArrayList<>(family.members());
            members.add(user.name());
            return save(family.withMembers(members), user.name() + "을(를) " + family.familyName() + " 가문에 추가했습니다.", user.name());
        }
    }

    public Result setLeader(String familyName, String leaderName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        Identity user = registeredUser(leaderName);
        if (user == null) return unknownUser(leaderName);
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            if (family.leader() != null) return Result.fail("이미 리더가 있는 가문입니다. 복수 리더는 허용되지 않습니다.");
            FamilyData other = store.containing(user.name());
            if (other != null && !other.familyName().equalsIgnoreCase(family.familyName())) {
                return Result.fail("해당 사용자는 이미 " + other.familyName() + " 가문에 소속되어 있습니다.");
            }
            List<String> members = new ArrayList<>(family.members());
            boolean newlyJoined = !family.contains(user.name());
            members.removeIf(name -> name.equalsIgnoreCase(user.name()));
            return save(family.withLeadership(user.name(), members), user.name() + "을(를) " + family.familyName() + " 가문의 리더로 지정했습니다.",
                    newlyJoined ? user.name() : null);
        }
    }

    /** 구성원을 새 리더로 바꾸고 지금 리더를 구성원으로 내림. 한 번에 저장하므로 리더가 없는 순간이 없음 */
    public Result changeLeader(String familyName, String memberName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            String next = family.members().stream().filter(name -> name.equalsIgnoreCase(memberName)).findFirst().orElse(null);
            if (next == null) return Result.fail("해당 가문에서 멤버를 찾을 수 없습니다.");
            List<String> members = new ArrayList<>(family.members());
            members.remove(next);
            if (family.leader() != null) members.add(family.leader());
            return save(family.withLeadership(next, members), next + "을(를) " + family.familyName() + " 가문의 리더로 지정했습니다.");
        }
    }

    public Result removeMember(String familyName, String memberName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            if (family.leader() != null && family.leader().equalsIgnoreCase(memberName)) {
                return Result.fail("리더는 멤버 추방 명령으로 제거할 수 없습니다. 먼저 member 명령으로 멤버로 강등하세요.");
            }
            List<String> members = new ArrayList<>(family.members());
            if (!members.removeIf(name -> name.equalsIgnoreCase(memberName))) return Result.fail("해당 가문에서 멤버를 찾을 수 없습니다.");
            return save(family.withMembers(members), memberName + "을(를) " + family.familyName() + " 가문에서 추방했습니다.");
        }
    }

    public void removeIdentity(String userName) {
        synchronized (store) {
            FamilyData family = store.containing(userName);
            if (family == null) return;
            FamilyData updated;
            if (family.leader() != null && family.leader().equalsIgnoreCase(userName)) {
                updated = family.withLeadership(null, family.members());
            } else {
                List<String> members = new ArrayList<>(family.members());
                members.removeIf(name -> name.equalsIgnoreCase(userName));
                updated = family.withMembers(members);
            }
            Result result = save(updated, "");
            if (!result.ok()) plugin.getLogger().warning("인증 계정 삭제 후 가문 소속을 정리하지 못했습니다 (" + userName + "): " + result.message());
        }
    }

    public Result merge(String first, String second, String priority) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        FamilyData a = store.byName(first);
        FamilyData b = store.byName(second);
        if (a == null || b == null) return Result.fail("가문을 찾을 수 없습니다.");
        if (a.equals(b)) return Result.fail("서로 다른 두 가문을 입력하세요.");
        FamilyData kept = priority == null || priority.isBlank() ? a : store.byName(priority);
        if (kept == null || !(kept.equals(a) || kept.equals(b))) return Result.fail("우선순위에는 합병하는 두 가문 중 하나를 입력하세요.");
        return absorb(kept.familyName(), (kept.equals(a) ? b : a).familyName());
    }

    /** 두 번째 가문의 모든 구성원을 첫 번째 가문의 멤버로 옮기고 두 번째 가문을 없앰 */
    public Result absorb(String keptName, String absorbedName) {
        FamilyData absorbed;
        FamilyData merged;
        synchronized (store) {
            FamilyData kept = store.byName(keptName);
            absorbed = store.byName(absorbedName);
            if (kept == null || absorbed == null || kept.equals(absorbed)) return Result.fail("가문을 찾을 수 없습니다.");
            List<String> members = new ArrayList<>(kept.members());
            String leader = kept.leader();
            for (String name : absorbed.participants()) {
                if (leader == null) leader = name; // 남는 가문에 리더가 없으면 합쳐진 가문의 리더가 맡음
                else if (!leader.equalsIgnoreCase(name) && members.stream().noneMatch(name::equalsIgnoreCase)) members.add(name);
            }
            merged = kept.withLeadership(leader, members);
            if (!familySettings().mergeIgnoresLimit() && !hasCapacity(kept, merged.participantCount())) return Result.fail("합치면 가문 최대 인원을 넘습니다.");
            try {
                store.save(merged);
                store.delete(absorbed.familyName());
            } catch (IOException e) {
                return Result.fail(errorMessage(e));
            }
        }
        auth.removeFamilyDiscord(absorbed);
        hooks.forEach(hook -> hook.merged(merged, absorbed));
        if (plugin.isEnabled()) {
            FamilyMergeEvent event = new FamilyMergeEvent(FamilyApiImpl.view(merged), FamilyApiImpl.view(absorbed));
            Scheduler.runGlobal(plugin, () -> Bukkit.getPluginManager().callEvent(event));
        }
        changed(absorbed, FamilyChangeEvent.Type.REMOVED);
        changed(merged, FamilyChangeEvent.Type.UPDATED);
        syncDiscord(merged, null);
        refreshOnlineNames();
        return Result.ok(absorbed.familyName() + " 가문을 " + merged.familyName() + " 가문에 합쳤습니다. 인원 " + merged.participantCount() + "명");
    }

    /**
     * 백업에 있던 모습으로 되돌림. 그사이 다른 가문의 구성원이 된 사람은 데려오고, 다른 가문의 리더가 된 사람은 두고 옴.
     * 백업 뒤에 들어온 구성원은 그대로 남음
     */
    public Result restore(FamilyData old) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        FamilyData restored;
        List<FamilyData> donors = new ArrayList<>();
        List<String> left = new ArrayList<>();
        boolean created;
        synchronized (store) {
            FamilyData now = store.byName(old.familyName());
            created = now == null;
            List<String> members = new ArrayList<>();
            String leader = null;
            try {
                for (String name : old.participants()) {
                    FamilyData other = store.containing(name);
                    if (other != null && !other.familyName().equalsIgnoreCase(old.familyName())) {
                        if (other.isLeader(name)) {
                            left.add(name);
                            continue;
                        }
                        FamilyData without = other.withMembers(other.members().stream().filter(member -> !member.equalsIgnoreCase(name)).toList());
                        store.save(without);
                        donors.removeIf(donor -> donor.familyName().equals(without.familyName()));
                        donors.add(without);
                    }
                    if (old.isLeader(name)) leader = name;
                    else members.add(name);
                }
                if (now != null) for (String name : now.participants()) if (!old.contains(name)) members.add(name);
                restored = new FamilyData(old.familyName(), leader, members, old.prefix(), old.description(), old.maxMembers(), now == null ? "" : now.discordCategoryId(), now == null ? "" : now.discordTextChannelId(),
                        now == null ? "" : now.discordVoiceChannelId(), old.spawn());
                if (created) store.create(restored);
                else store.save(restored);
            } catch (IOException e) {
                return Result.fail(errorMessage(e));
            }
        }
        for (FamilyData donor : donors) {
            changed(donor, FamilyChangeEvent.Type.UPDATED);
            syncDiscord(donor, null);
        }
        changed(restored, created ? FamilyChangeEvent.Type.CREATED : FamilyChangeEvent.Type.UPDATED);
        syncDiscord(restored, null);
        refreshOnlineNames();
        return Result.ok(restored.familyName() + " 가문을 " + (created ? "다시 만들었습니다" : "되돌렸습니다") + " (인원 " + restored.participantCount() + "명)."
                + (left.isEmpty() ? "" : " 다른 가문의 리더라서 데려오지 못한 사람: " + String.join(", ", left) + "."));
    }

    /** 산개 위치를 저장 */
    public boolean setSpawn(String familyName, FamilySpawn spawn) {
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return false;
            try {
                store.save(family.withSpawn(spawn));
                return true;
            } catch (IOException e) {
                plugin.getLogger().warning("가문 위치를 저장하지 못했습니다 (" + familyName + "): " + e.getMessage());
                return false;
            }
        }
    }

    /** 인증을 쓰지 않는 서버에서 마인크래프트 이름이 바뀐 구성원을 따라감 */
    void renamed(String before, String after) {
        synchronized (store) {
            FamilyData family = store.containing(before);
            if (family == null) return;
            FamilyData updated = family.isLeader(before) ? family.withLeadership(after, family.members())
                    : family.withMembers(family.members().stream().map(name -> name.equalsIgnoreCase(before) ? after : name).toList());
            save(updated, "");
        }
    }

    public void notifyDiscord(FamilyData family, String message) {
        if (linked() && familySettings().discordEnabled()) auth.sendFamilyDiscord(family, message);
    }

    public Result setPrefix(String familyName, String prefix) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            String value = prefix == null || prefix.equalsIgnoreCase("none") || prefix.equals("-") ? "" : prefix;
            return save(family.withPrefix(value), "가문 접두사를 변경했습니다.");
        }
    }

    public Result setDescription(String familyName, String description) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            return save(family.withDescription(description), "가문 소개를 변경했습니다.");
        }
    }

    public Result setMaxMembers(String familyName, int maxMembers) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        if (maxMembers < 0) return Result.fail("최대 인원은 0 이상이어야 합니다. 0은 무제한입니다.");
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            if (maxMembers > 0 && maxMembers < family.participantCount()) return Result.fail("현재 인원보다 작은 값으로 설정할 수 없습니다.");
            return save(family.withMaxMembers(maxMembers), "가문 최대 인원을 " + (maxMembers == 0 ? "무제한" : maxMembers) + "(으)로 설정했습니다.");
        }
    }

    public Result listFamilies() {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        List<FamilyData> families = store.all();
        if (families.isEmpty()) return Result.ok("생성된 가문이 없습니다.");
        String listing = families.stream().map(family -> family.familyName() + " (리더: "
                + (family.leader() == null ? "없음" : family.leader()) + ", 인원: " + family.participantCount() + ")")
                .reduce((first, second) -> first + "\n" + second).orElse("");
        return Result.ok("가문 목록 (" + families.size() + ")\n" + listing);
    }

    public Result info(String familyName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        FamilyData family = store.byName(familyName);
        if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
        return Result.ok("가문: " + family.familyName()
                + "\n리더: " + (family.leader() == null ? "없음" : family.leader())
                + "\n멤버 (" + family.members().size() + "): " + (family.members().isEmpty() ? "없음" : String.join(", ", family.members()))
                + "\n접두사: " + (family.prefix().isBlank() ? "없음" : family.prefix())
                + "\n인원: " + family.participantCount() + "/" + (effectiveMax(family) == 0 ? "무제한" : effectiveMax(family))
                + (family.description().isBlank() ? "" : "\n소개: " + family.description()));
    }

    public String displayName(String userName) {
        FamilyData family = enabled() ? store.containing(userName) : null;
        if (family == null) return Mini.escape(userName);
        String template = familySettings().displayFormat();
        String rendered = template.replace("<prefix>", family.prefix()).replace("<name>", Mini.escape(userName));
        return Mini.mm(rendered);
    }

    public void refreshOnlineNames() {
        if (!plugin.isEnabled()) return;
        boolean rename = linked() ? auth.settings().renameMinecraft() : enabled() && familySettings().applyDisplayName();
        Scheduler.runGlobal(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                Identity user = identity(player.getUniqueId());
                if (user == null) continue;
                Scheduler.runEntity(plugin, player, () -> {
                    if (rename) {
                        String name = displayName(user.name());
                        DarkforestImpl.get().platform().playerName(player, name);
                        DarkforestImpl.get().platform().listName(player, name);
                    }
                    applyLeaderSkin(player, user);
                });
            }
        });
    }

    private Result save(FamilyData family, String success) {
        return save(family, success, null);
    }

    private Result save(FamilyData family, String success, String joinedUserName) {
        try {
            store.save(family);
            changed(family, FamilyChangeEvent.Type.UPDATED);
            syncDiscord(family, joinedUserName);
            refreshOnlineNames();
            return Result.ok(success);
        } catch (IOException e) {
            return Result.fail(errorMessage(e));
        }
    }

    private void changed(FamilyData family, FamilyChangeEvent.Type type) {
        if (!plugin.isEnabled()) return;
        FamilyChangeEvent event = new FamilyChangeEvent(FamilyApiImpl.view(family), type);
        Scheduler.runGlobal(plugin, () -> Bukkit.getPluginManager().callEvent(event));
    }

    /** 한 명도 더 받을 수 없는지 */
    public boolean full(FamilyData family) { return !hasCapacity(family, family.participantCount() + 1); }

    /** 리더를 포함한 최대 인원. 0이면 무제한 */
    public int maxMembers(FamilyData family) { return effectiveMax(family); }

    private boolean hasCapacity(FamilyData family, int nextCount) {
        int max = effectiveMax(family);
        return max == 0 || nextCount <= max;
    }

    /** 강화로 늘어난 인원을 뺀 설정값. 0이면 무제한 */
    public int configuredMaxMembers(FamilyData family) { return familySettings().effectiveMaxMembers(family); }

    private int effectiveMax(FamilyData family) {
        int max = familySettings().effectiveMaxMembers(family);
        // 파일런 강화로 늘어난 인원. 무제한이면 그대로
        return max == 0 || darkforest.pylonService() == null ? max : max + (int) darkforest.pylonService().upgrades().number(family.familyName(), "max-members");
    }

    private FamilySettings familySettings() {
        return FamilySettings.from(plugin.getConfig());
    }

    public void syncDiscordChannels() {
        if (!enabled() || !linked()) return;
        for (FamilyData family : store.all()) syncDiscord(family, null);
    }

    /** 이 사람이 따라야 할 가문 리더. 리더 스킨을 쓰지 않거나, 가문이 없거나, 본인이 리더면 null */
    public Identity skinLeader(Identity user) {
        if (user == null || !enabled() || !familySettings().followLeaderSkin()) return null;
        FamilyData family = store.containing(user.name());
        if (family == null || family.leader() == null || family.leader().equalsIgnoreCase(user.name())) return null;
        return identity(family.leader());
    }

    public void applyLeaderSkin(Player player, Identity user) {
        Identity leader = skinLeader(user);
        if (leader == null) return;

        Player onlineLeader = Bukkit.getPlayer(leader.uniqueId());
        CompletableFuture<Skin> skin = onlineLeader != null
                ? CompletableFuture.completedFuture(DarkforestImpl.get().platform().skinOf(onlineLeader))
                : DarkforestImpl.get().platform().findSkin(leader.uniqueId(), leader.minecraftName());
        skin.thenAccept(found -> {
            if (found == null) return;
            Scheduler.runEntity(plugin, player, () -> {
                if (player.isOnline()) DarkforestImpl.get().platform().skin(player, found);
            });
        }).exceptionally(error -> {
            plugin.getLogger().warning("가문 리더 스킨을 불러오지 못했습니다 (" + leader.name() + "): " + error.getMessage());
            return null;
        });
    }

    private void syncDiscord(FamilyData family, String joinedUserName) {
        if (!linked() || !familySettings().discordEnabled()) return;
        auth.syncFamilyDiscord(family, joinedUserName);
    }

    /** 인증을 껐을 때는 접속한 적 없는 플레이어도 조회하므로 비동기 스레드에서 호출 */
    private Identity registeredUser(String userName) {
        if (userName == null) return null;
        return linked() ? identity(userName) : players.find(userName);
    }

    private Result unknownUser(String userName) {
        return Result.fail("사용자를 찾을 수 없습니다. 인증을 켰다면 등록 이름, 껐다면 마인크래프트 이름을 입력하세요: " + Objects.toString(userName, ""));
    }

    private Result requireEnabled() {
        return enabled() ? null : Result.fail("가문 시스템이 꺼져 있습니다 (team.yml family.enabled).");
    }

    private static String errorMessage(IOException exception) {
        return exception.getMessage() == null ? "가문 파일을 저장하지 못했습니다." : exception.getMessage();
    }
}
