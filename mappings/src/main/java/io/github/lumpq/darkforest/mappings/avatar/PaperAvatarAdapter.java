package io.github.lumpq.darkforest.mappings.avatar;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.avatar.adapter.AvatarAdapter;
import org.bukkit.entity.Mannequin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public abstract class PaperAvatarAdapter implements AvatarAdapter {
    private static final String RESOLVABLE_PROFILE = "io.papermc.paper.datacomponent.item.ResolvableProfile";
    private final String minecraftVersion;

    protected PaperAvatarAdapter(String minecraftVersion) {
        this.minecraftVersion = java.util.Objects.requireNonNull(minecraftVersion, "minecraftVersion");
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public void setProfile(Mannequin mannequin, PlayerProfile profile) {
        try {
            Class<?> profileType = Class.forName(RESOLVABLE_PROFILE, true, mannequin.getClass().getClassLoader());
            Method factory = compatibleMethod(profileType, "resolvableProfile", profile);
            if (factory == null) throw new NoSuchMethodException("ResolvableProfile.resolvableProfile(PlayerProfile)");
            Object resolvableProfile = factory.invoke(null, profile);
            Method setter = compatibleMethod(mannequin.getClass(), "setProfile", resolvableProfile);
            if (setter == null) throw new NoSuchMethodException("Mannequin.setProfile(ResolvableProfile)");
            setter.invoke(mannequin, resolvableProfile);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException("마네킹 스킨 프로필을 적용하지 못했습니다.", cause);
        } catch (ReflectiveOperationException | LinkageError exception) {
            throw new IllegalStateException("서버의 마네킹 프로필 API를 찾지 못했습니다.", exception);
        }
    }

    @Override
    public void setPose(Mannequin mannequin, String pose) {
        try {
            Method setter = null;
            for (Method method : mannequin.getClass().getMethods()) {
                if (method.getName().equals("setPose") && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isEnum()) {
                    setter = method;
                    break;
                }
            }
            if (setter == null) throw new NoSuchMethodException("Mannequin.setPose(Pose)");
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object value = Enum.valueOf((Class<? extends Enum>) setter.getParameterTypes()[0], pose);
            setter.invoke(mannequin, value);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException("마네킹 자세를 적용하지 못했습니다.", cause);
        } catch (ReflectiveOperationException | LinkageError exception) {
            throw new IllegalStateException("서버의 마네킹 자세 API를 찾지 못했습니다.", exception);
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
