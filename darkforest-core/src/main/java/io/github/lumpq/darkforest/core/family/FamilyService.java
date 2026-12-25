package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthService;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.platform.Skin;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.family.event.FamilyChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/** 인증 사용자와 연결된 가문의 관리와 이름 표시 */
public final class FamilyService {
    public record Result(boolean ok, String message) {
        private static Result ok(String message) { return new Result(true, message); }
        private static Result fail(String message) { return new Result(false, message); }
    }

    private final JavaPlugin plugin;
    private final AuthService auth;
    private final FamilyStore store;
    private volatile boolean netherWarned;

    public FamilyService(DarkforestImpl darkforest, AuthService auth) {
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.store = new FamilyStore(plugin.getDataFolder(), plugin.getLogger());
    }

    public void load() {
        store.load();
    }

    public FamilyStore store() {
        return store;
    }

    public boolean enabled() {
        return auth.settings() != null && auth.settings().enabled()
                && familySettings().enabled();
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
        AuthUser leader = leaderName == null || leaderName.isBlank() ? null : registeredUser(leaderName);
        if (leaderName != null && !leaderName.isBlank() && leader == null) return unknownUser(leaderName);
        FamilyData created;
        synchronized (store) {
            if (store.byName(familyName) != null) return Result.fail("이미 존재하는 가문입니다.");
            if (leader != null && store.containing(leader.userName()) != null) return Result.fail("해당 인증 사용자는 이미 다른 가문에 소속되어 있습니다.");
            created = familySettings().newFamily(familyName, leader == null ? null : leader.userName());
            try {
                store.create(created);
            } catch (IOException e) {
                return Result.fail(errorMessage(e));
            }
        }
        changed(created, FamilyChangeEvent.Type.CREATED);
        syncDiscord(created, leader == null ? null : leader.userName());
        refreshOnlineNames();
        return Result.ok("가문 " + familyName + "을(를) 생성했습니다."
                + (leader == null ? "" : " 리더: " + leader.userName()));
    }

    public Result remove(String familyName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        try {
            FamilyData deleted = store.delete(familyName);
            if (deleted == null) return Result.fail("가문을 찾을 수 없습니다.");
            changed(deleted, FamilyChangeEvent.Type.REMOVED);
            auth.removeFamilyDiscord(deleted);
            refreshOnlineNames();
            return Result.ok("가문 " + deleted.familyName() + "을(를) 삭제했습니다.");
        } catch (IOException e) {
            return Result.fail(errorMessage(e));
        }
    }

    public Result addMember(String familyName, String memberName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        AuthUser user = registeredUser(memberName);
        if (user == null) return unknownUser(memberName);
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            if (family.leader() != null && family.leader().equalsIgnoreCase(user.userName())) {
                List<String> members = new ArrayList<>(family.members());
                members.add(user.userName());
                return save(family.withLeadership(null, members), "리더 " + user.userName() + "을(를) 멤버로 강등했습니다.");
            }
            if (family.contains(user.userName())) return Result.fail("이미 해당 가문의 멤버입니다.");
            FamilyData other = store.containing(user.userName());
            if (other != null) return Result.fail("해당 인증 사용자는 이미 " + other.familyName() + " 가문에 소속되어 있습니다.");
            if (!hasCapacity(family, family.participantCount() + 1)) return Result.fail("가문 최대 인원에 도달했습니다.");
            List<String> members = new ArrayList<>(family.members());
            members.add(user.userName());
            return save(family.withMembers(members), user.userName() + "을(를) " + family.familyName() + " 가문에 추가했습니다.", user.userName());
        }
    }

    public Result setLeader(String familyName, String leaderName) {
        Result unavailable = requireEnabled();
        if (unavailable != null) return unavailable;
        AuthUser user = registeredUser(leaderName);
        if (user == null) return unknownUser(leaderName);
        synchronized (store) {
            FamilyData family = store.byName(familyName);
            if (family == null) return Result.fail("가문을 찾을 수 없습니다.");
            if (family.leader() != null) return Result.fail("이미 리더가 있는 가문입니다. 복수 리더는 허용되지 않습니다.");
            FamilyData other = store.containing(user.userName());
            if (other != null && !other.familyName().equalsIgnoreCase(family.familyName())) {
                return Result.fail("해당 인증 사용자는 이미 " + other.familyName() + " 가문에 소속되어 있습니다.");
            }
            List<String> members = new ArrayList<>(family.members());
            boolean newlyJoined = !family.contains(user.userName());
            members.removeIf(name -> name.equalsIgnoreCase(user.userName()));
            return save(family.withLeadership(user.userName(), members), user.userName() + "을(를) " + family.familyName() + " 가문의 리더로 지정했습니다.",
                    newlyJoined ? user.userName() : null);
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

    public String displayName(AuthUser user) {
        if (!enabled()) return Mini.escape(user.userName());
        FamilyData family = store.containing(user.userName());
        if (family == null) return Mini.escape(user.userName());
        String template = familySettings().displayFormat();
        String rendered = template.replace("<prefix>", family.prefix()).replace("<name>", user.userName());
        return Mini.mm(rendered);
    }

    public void refreshOnlineNames() {
        if (!plugin.isEnabled()) return;
        Scheduler.runGlobal(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                AuthUser user = auth.store().byUuid(player.getUniqueId());
                if (user == null) continue;
                Scheduler.runEntity(plugin, player, () -> {
                    if (auth.settings().renameMinecraft()) {
                        String name = displayName(user);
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

    private boolean hasCapacity(FamilyData family, int nextCount) {
        int max = effectiveMax(family);
        return max == 0 || nextCount <= max;
    }

    private int effectiveMax(FamilyData family) {
        return familySettings().effectiveMaxMembers(family);
    }

    private FamilySettings familySettings() {
        return FamilySettings.from(plugin.getConfig());
    }

    public void syncDiscordChannels() {
        if (!enabled()) return;
        for (FamilyData family : store.all()) syncDiscord(family, null);
    }

    public void applyLeaderSkin(Player player, AuthUser user) {
        if (!enabled() || !familySettings().followLeaderSkin()) return;
        FamilyData family = store.containing(user.userName());
        if (family == null || family.leader() == null || family.leader().equalsIgnoreCase(user.userName())) return;
        AuthUser leader = auth.store().byName(family.leader());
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
            plugin.getLogger().warning("가문 리더 스킨을 불러오지 못했습니다 (" + family.familyName() + "): " + error.getMessage());
            return null;
        });
    }

    private void syncDiscord(FamilyData family, String joinedUserName) {
        if (!familySettings().discordEnabled()) return;
        auth.syncFamilyDiscord(family, joinedUserName);
    }

    private AuthUser registeredUser(String userName) {
        return userName == null ? null : auth.store().byName(userName);
    }

    private Result unknownUser(String userName) {
        return Result.fail("인증 시스템에 등록된 userName을 찾을 수 없습니다: " + Objects.toString(userName, ""));
    }

    private Result requireEnabled() {
        return enabled() ? null : Result.fail("가문 시스템은 auth.enabled와 family.enabled가 모두 켜져 있어야 사용할 수 있습니다.");
    }

    private static String errorMessage(IOException exception) {
        return exception.getMessage() == null ? "가문 파일을 저장하지 못했습니다." : exception.getMessage();
    }
}
