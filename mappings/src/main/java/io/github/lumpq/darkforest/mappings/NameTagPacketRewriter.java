package io.github.lumpq.darkforest.mappings;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class NameTagPacketRewriter {
    private static final String PLAYER_INFO_PACKET = "ClientboundPlayerInfoUpdatePacket";
    private static final String TEAM_PACKET = "ClientboundSetPlayerTeamPacket";

    private final NameTagMappingResolver nameResolver;

    NameTagPacketRewriter(NameTagMappingResolver nameResolver) {
        this.nameResolver = nameResolver;
    }

    Object rewrite(Object packet) {
        String packetName = packet.getClass().getSimpleName();
        try {
            if (PLAYER_INFO_PACKET.equals(packetName)) return rewritePlayerInfo(packet);
            if (TEAM_PACKET.equals(packetName)) return rewriteTeam(packet);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Leave an unknown packet shape untouched rather than corrupting the connection.
        }
        return packet;
    }

    private Object rewritePlayerInfo(Object packet) throws ReflectiveOperationException {
        Object actions = invoke(packet, "actions");
        if (!(actions instanceof EnumSet<?> actionSet) || actionSet.stream().noneMatch(action -> "ADD_PLAYER".equals(action.name()))) {
            return packet;
        }
        Object entriesValue = invoke(packet, "entries");
        if (!(entriesValue instanceof List<?> entries)) return packet;

        List<Object> renamedEntries = new ArrayList<>(entries.size());
        boolean changed = false;
        for (Object entry : entries) {
            Object profile = invoke(entry, "profile");
            UUID id = (UUID) invoke(profile, "id", "getId");
            NameTagMapping mapping = nameResolver.byUuid(id);
            if (mapping == null || unusable(mapping.userName()) || mapping.userName().equals(profileName(profile))) {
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
                    && Collection.class.isAssignableFrom(types[1])) {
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
            NameTagMapping mapping = nameResolver.byMinecraftName(original);
            if (mapping == null || unusable(mapping.userName()) || mapping.userName().equals(original)) {
                renamedPlayers.add(original);
            } else {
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
        Class<?>[] parameterTypes = new Class<?>[components.length];
        Object[] arguments = new Object[components.length];
        for (int i = 0; i < components.length; i++) {
            RecordComponent component = components[i];
            parameterTypes[i] = component.getType();
            Method accessor = component.getAccessor();
            accessor.setAccessible(true);
            Object value = accessor.invoke(entry);
            arguments[i] = value == oldProfile ? newProfile : value;
        }
        Constructor<?> constructor = type.getDeclaredConstructor(parameterTypes);
        constructor.setAccessible(true);
        return constructor.newInstance(arguments);
    }

    private static Object copyProfile(Object profile, String name) throws ReflectiveOperationException {
        UUID id = (UUID) invoke(profile, "id", "getId");
        Constructor<?> constructor = profile.getClass().getDeclaredConstructor(UUID.class, String.class);
        constructor.setAccessible(true);
        Object renamed = constructor.newInstance(id, name);
        Object originalProperties = invoke(profile, "properties", "getProperties");
        Object renamedProperties = invoke(renamed, "properties", "getProperties");
        copyProperties(originalProperties, renamedProperties);
        return renamed;
    }

    private static void copyProperties(Object source, Object target) throws ReflectiveOperationException {
        for (Method method : target.getClass().getMethods()) {
            if ("putAll".equals(method.getName()) && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isInstance(source)) {
                method.invoke(target, source);
                return;
            }
        }
        if (source instanceof Map<?, ?> sourceMap && target instanceof Map<?, ?> targetMap) {
            @SuppressWarnings("unchecked")
            Map<Object, Object> writable = (Map<Object, Object>) targetMap;
            writable.putAll(sourceMap);
        }
    }

    private static String profileName(Object profile) throws ReflectiveOperationException {
        return String.valueOf(invoke(profile, "name", "getName"));
    }

    private static Object invoke(Object target, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            try {
                Method method = target.getClass().getMethod(name);
                method.setAccessible(true);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) { }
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

    private static boolean unusable(String name) {
        return name == null || name.isBlank() || name.length() > 16;
    }
}
