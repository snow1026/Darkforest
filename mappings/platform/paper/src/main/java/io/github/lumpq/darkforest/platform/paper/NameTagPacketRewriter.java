package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.nametag.NameTagMapping;
import io.github.lumpq.darkforest.core.version.nametag.NameTagMappingResolver;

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
    private final NameTagMappingResolver resolver;

    NameTagPacketRewriter(NameTagMappingResolver resolver) {
        this.resolver = resolver;
    }

    Object rewrite(Object packet, boolean playerInfo, boolean team) {
        try {
            if (playerInfo) return rewritePlayerInfo(packet);
            if (team) return rewriteTeam(packet);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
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
            UUID uuid = (UUID) invoke(profile, "id", "getId");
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

    private static Object copyProfile(Object profile, String name) throws ReflectiveOperationException {
        UUID id = (UUID) invoke(profile, "id", "getId");
        Constructor<?> constructor = profile.getClass().getDeclaredConstructor(UUID.class, String.class);
        constructor.setAccessible(true);
        Object copy = constructor.newInstance(id, name);
        copyProperties(invoke(profile, "properties", "getProperties"),
                invoke(copy, "properties", "getProperties"));
        return copy;
    }

    private static void copyProperties(Object source, Object target) throws ReflectiveOperationException {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals("putAll") && method.getParameterCount() == 1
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
