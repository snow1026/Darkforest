package io.github.lumpq.darkforest.auth;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 서버의 실제 프로필은 그대로 두고, 클라이언트에 보내는 패킷의 이름만 userName 으로 바꿉니다.
 * 머리 위 이름표와 팀(색상, 이름표 숨김 등)이 함께 동작합니다.
 * ProtocolLib 이 있을 때만 이 클래스를 사용해야 합니다.
 */
public final class NameTagPackets extends PacketAdapter {
    private final AuthService auth;

    private NameTagPackets(Plugin plugin, AuthService auth) {
        super(plugin, ListenerPriority.NORMAL, PacketType.Play.Server.PLAYER_INFO, PacketType.Play.Server.SCOREBOARD_TEAM);
        this.auth = auth;
    }

    /** 플러그인이 꺼지면 ProtocolLib 이 자동으로 해제합니다. */
    public static void register(Plugin plugin, AuthService auth) {
        ProtocolLibrary.getProtocolManager().addPacketListener(new NameTagPackets(plugin, auth));
    }

    @Override
    public void onPacketSending(PacketEvent event) {
        AuthSettings settings = auth.settings();
        if (settings == null || !settings.enabled() || !settings.renameMinecraft()) return;
        if (event.getPacketType() == PacketType.Play.Server.PLAYER_INFO) {
            renameProfiles(event);
        } else {
            renameTeamMembers(event);
        }
    }

    private void renameProfiles(PacketEvent event) {
        PacketContainer packet = event.getPacket();
        if (!packet.getPlayerInfoActions().read(0).contains(EnumWrappers.PlayerInfoAction.ADD_PLAYER)) return;

        List<PlayerInfoData> result = new ArrayList<>();
        boolean changed = false;
        for (PlayerInfoData data : packet.getPlayerInfoDataLists().read(1)) {
            WrappedGameProfile profile = data == null ? null : data.getProfile();
            AuthUser user = profile == null ? null : auth.store().byUuid(data.getProfileId());
            if (user == null || !usable(user.userName()) || user.userName().equals(profile.getName())) {
                result.add(data);
                continue;
            }
            WrappedGameProfile renamed = new WrappedGameProfile(data.getProfileId(), user.userName());   // 스킨 유지
            result.add(new PlayerInfoData(data.getProfileId(), data.getLatency(), data.isListed(),
                    data.getGameMode(), renamed, data.getDisplayName(), data.isShowHat(),
                    data.getListOrder(), data.getRemoteChatSessionData()));
            changed = true;
        }
        if (!changed) return;
        PacketContainer copy = packet.shallowClone();   // 다른 수신자의 패킷에 영향이 없도록 복사
        copy.getPlayerInfoDataLists().write(1, result);
        event.setPacket(copy);
    }

    /** 클라이언트는 이름으로 팀을 찾으므로 팀 구성원 이름도 같이 바꿔야 합니다. */
    private void renameTeamMembers(PacketEvent event) {
        PacketContainer packet = event.getPacket();
        Collection<?> members = packet.getSpecificModifier(Collection.class).readSafely(0);
        if (members == null || members.isEmpty()) return;

        List<AuthUser> users = auth.store().all();
        List<Object> result = new ArrayList<>();
        boolean changed = false;
        for (Object member : members) {
            Object name = member;
            for (AuthUser user : users) {
                if (user.minecraftName().equals(member) && usable(user.userName()) && !user.userName().equals(member)) {
                    name = user.userName();
                    changed = true;
                    break;
                }
            }
            result.add(name);
        }
        if (!changed) return;
        PacketContainer copy = packet.shallowClone();
        copy.getSpecificModifier(Collection.class).write(0, result);
        event.setPacket(copy);
    }

    /** 프로토콜의 이름 길이 제한 */
    private static boolean usable(String name) {
        return name.length() <= 16;
    }
}
