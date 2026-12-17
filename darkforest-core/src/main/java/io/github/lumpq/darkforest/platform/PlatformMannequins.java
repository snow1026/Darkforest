package io.github.lumpq.darkforest.platform;

import org.bukkit.entity.Mannequin;
import org.bukkit.profile.PlayerProfile;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class PlatformMannequins {
    private static final String RESOLVABLE_PROFILE = "io.papermc.paper.datacomponent.item.ResolvableProfile";

    private PlatformMannequins() {}

    public static void setProfile(Mannequin mannequin, PlayerProfile profile) {
        try {
            Method spigotMethod = compatibleMethod(mannequin.getClass(), "setPlayerProfile", profile);
            if (spigotMethod != null) {
                spigotMethod.invoke(mannequin, profile);
                return;
            }

            Class<?> profileType = Class.forName(RESOLVABLE_PROFILE, true, mannequin.getClass().getClassLoader());
            Method factory = compatibleMethod(profileType, "resolvableProfile", profile);
            if (factory == null) throw new NoSuchMethodException("ResolvableProfile.resolvableProfile(PlayerProfile)");
            Object resolvableProfile = factory.invoke(null, profile);
            Method paperMethod = compatibleMethod(mannequin.getClass(), "setProfile", resolvableProfile);
            if (paperMethod == null) throw new NoSuchMethodException("Mannequin.setProfile(ResolvableProfile)");
            paperMethod.invoke(mannequin, resolvableProfile);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException("마네킹 스킨 프로필을 적용하지 못했습니다.", cause);
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException("서버의 마네킹 프로필 API를 찾지 못했습니다.", e);
        }
    }

    private static Method compatibleMethod(Class<?> type, String name, Object argument) {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isInstance(argument)) return method;
        }
        return null;
    }
}
