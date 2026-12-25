package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.nametag.NameTagMapping;
import io.github.lumpq.darkforest.core.version.nametag.NameTagMappingResolver;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class NameTagPacketRewriter {
    private final NameTagMappingResolver resolver;
    private final Consumer<Exception> onFailure;
    private final AtomicBoolean failed = new AtomicBoolean();

    /** @param onFailure 처음 실패했을 때 한 번만 호출. 실패한 패킷은 원래 이름으로 보냄 */
    NameTagPacketRewriter(NameTagMappingResolver resolver, Consumer<Exception> onFailure) {
        this.resolver = resolver;
        this.onFailure = onFailure;
    }

    Object rewrite(Object packet, boolean playerInfo, boolean team) {
        try {
            if (playerInfo) return rewritePlayerInfo(packet);
            if (team) return rewriteTeam(packet);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (failed.compareAndSet(false, true)) onFailure.accept(e);
        }
        return packet;
    }

    private Object rewritePlayerInfo(Object packet) throws ReflectiveOperationException {
        Object actions = invoke(packet, "actions");
        if (!(actions instanceof EnumSet<?> actionSet)
                || actionSet.stream().noneMatch(action -> "ADD_PLAYER".equals(action.name()))) return packet;
        Object entryValue = invoke(packet, "entries");
        if (!(entryValue instanceof List<?> entries)) return packet;
        List<Object> renamedEntries = new ArrayList<>(entries.size());
        boolean changed = false;
        for (Object entry : entries) {
            Object profile = invoke(entry, "profile");
            UUID uuid = (UUID) invoke(profile, "id");
            NameTagMapping mapping = resolver.byUuid(uuid);
            if (unusable(mapping) || mapping.userName().equals(profileName(profile))) {
                renamedEntries.add(entry);
                continue;
            }
            Object renamedProfile = copyProfile(profile, mapping.userName());
            renamedEntries.add(copyEntry(entry, profile, renamedProfile));
            changed = true;
        }
        if (!changed) return packet;
        for (Constructor<?> constructor : packet.getClass().getDeclaredConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length == 2 && EnumSet.class.isAssignableFrom(types[0])
                    && types[1] == List.class) { // Collection<ServerPlayer>를 받는 생성자와 구분
                constructor.setAccessible(true);
                return constructor.newInstance(actionSet.clone(), renamedEntries);
            }
        }
        throw new NoSuchMethodException("Player info packet copy constructor was not found");
    }

    private Object rewriteTeam(Object packet) throws ReflectiveOperationException {
        Object playersValue = invoke(packet, "getPlayers", "players");
        if (!(playersValue instanceof Collection<?> players) || players.isEmpty()) return packet;
        List<String> renamedPlayers = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object playerName : players) {
            String original = String.valueOf(playerName);
            NameTagMapping mapping = resolver.byMinecraftName(original);
            if (unusable(mapping) || mapping.userName().equals(original)) renamedPlayers.add(original);
            else {
                renamedPlayers.add(mapping.userName());
                changed = true;
            }
        }
        if (!changed) return packet;
        String teamName = String.valueOf(invoke(packet, "getName", "name"));
        int method = (int) readField(packet, "method");
        Object parameters = readField(packet, "parameters");
        for (Constructor<?> constructor : packet.getClass().getDeclaredConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length == 4 && types[0] == String.class && types[1] == int.class
                    && Optional.class.isAssignableFrom(types[2])
                    && Collection.class.isAssignableFrom(types[3])) {
                constructor.setAccessible(true);
                return constructor.newInstance(teamName, method, parameters, renamedPlayers);
            }
        }
        throw new NoSuchMethodException("Team packet copy constructor was not found");
    }

    private static Object copyEntry(Object entry, Object oldProfile, Object newProfile)
            throws ReflectiveOperationException {
        Class<?> type = entry.getClass();
        RecordComponent[] components = type.getRecordComponents();
        if (components == null) throw new NoSuchMethodException("Player info entry is not a record");
        Class<?>[] types = new Class<?>[components.length];
        Object[] values = new Object[components.length];
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            Method accessor = components[i].getAccessor();
            accessor.setAccessible(true);
            Object value = accessor.invoke(entry);
            values[i] = value == oldProfile ? newProfile : value;
        }
        Constructor<?> constructor = type.getDeclaredConstructor(types);
        constructor.setAccessible(true);
        return constructor.newInstance(values);
    }

    /** 1.21.9부터 프로필과 속성은 수정할 수 없으므로 같은 속성을 넣어 새로 만듦 */
    private static Object copyProfile(Object profile, String name) throws ReflectiveOperationException {
        Object properties = invoke(profile, "properties");
        for (Constructor<?> constructor : profile.getClass().getDeclaredConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length == 3 && types[0] == UUID.class && types[1] == String.class && types[2].isInstance(properties)) {
                constructor.setAccessible(true);
                return constructor.newInstance(invoke(profile, "id"), name, properties);
            }
        }
        throw new NoSuchMethodException("Game profile copy constructor was not found");
    }

    private static String profileName(Object profile) throws ReflectiveOperationException {
        return String.valueOf(invoke(profile, "name"));
    }

    private static Object invoke(Object target, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            try {
                Method method = target.getClass().getMethod(name);
                method.setAccessible(true);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(String.join("/", names) + " on " + target.getClass().getName());
    }

    private static Object readField(Object target, String name) throws ReflectiveOperationException {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name + " on " + target.getClass().getName());
    }

    private static boolean unusable(NameTagMapping mapping) {
        return mapping == null || mapping.userName() == null || mapping.userName().isBlank() || mapping.userName().length() > 16;
    }
}
