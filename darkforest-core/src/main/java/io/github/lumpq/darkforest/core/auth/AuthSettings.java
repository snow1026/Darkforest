package io.github.lumpq.darkforest.core.auth;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * players.yml 의 auth 구역을 읽어둔 스냅샷.
 * 디스코드/비동기 스레드에서도 안전하게 읽을 수 있도록 리로드 때마다 새로 만듭니다.
 */
public record AuthSettings(
        boolean enabled,
        boolean bypassOps,
        boolean useUserName,
        boolean renameMinecraft,
        boolean renameDiscord,
        String uuidMode,
        Pattern userNamePattern,
        int maxPerDiscord,
        String token,
        String guildId,
        String commandChannelId,
        String logChannelId,
        List<String> registerRoleIds,
        List<String> adminRoleIds,
        String registeredRoleId,
        String faceUrl,
        String prefix,
        Map<Action, CommandFormat> commands,
        Map<String, String> messages,
        EvaluationSettings evaluation
) {
    public enum Action {
        REGISTER("register", "등록 {minecraft} {username}"),
        DELETE("delete", "등록삭제 {username}"),
        BLOCK("block", "등록차단 {username}"),
        UNBLOCK("unblock", "차단해제 {username}"),
        STOP("stop", "등록정지"),
        START("start", "등록시작");

        public final String key;
        public final String defaultFormat;

        Action(String key, String defaultFormat) {
            this.key = key;
            this.defaultFormat = defaultFormat;
        }
    }

    /** "등록 {minecraft} {username}" -> name="등록", args=[minecraft, username] */
    public record CommandFormat(String name, List<String> args) {}

    public boolean slash() {
        return prefix.equals("/");
    }

    public String message(String key) {
        return messages.getOrDefault(key, key);
    }

    boolean discordRegistrationLimitReached(long registeredCount, boolean admin) {
        return !admin && maxPerDiscord > 0 && registeredCount >= maxPerDiscord;
    }

    /** 디스코드/게임에 보여줄 사용법 */
    public String usage(Action action) {
        CommandFormat f = commands.get(action);
        StringBuilder out = new StringBuilder(prefix).append(f.name());
        for (String arg : f.args()) {
            out.append(arg.equals("minecraft") ? " <minecraftName>" : " <userName>");
        }
        return out.toString();
    }

    public static AuthSettings load(FileConfiguration c) {
        boolean useUserName = c.getBoolean("auth.use-username", true);

        Map<Action, CommandFormat> commands = new HashMap<>();
        for (Action action : Action.values()) {
            CommandFormat format = parse(action, c.getString("auth.commands." + action.key, action.defaultFormat), useUserName);
            if (format == null) format = parse(action, action.defaultFormat, useUserName);
            commands.put(action, format);
        }

        Map<String, String> messages = new HashMap<>();
        var defaults = c.getDefaults() == null ? null : c.getDefaults().getConfigurationSection("auth.messages");
        if (defaults != null) {
            for (String k : defaults.getKeys(false)) messages.put(k, defaults.getString(k, ""));
        }
        var section = c.getConfigurationSection("auth.messages");
        if (section != null) {
            for (String k : section.getKeys(false)) messages.put(k, section.getString(k, ""));
        }

        Pattern pattern;
        try {
            pattern = Pattern.compile(c.getString("auth.username-pattern", "^[A-Za-z0-9_가-힣]{2,16}$"));
        } catch (RuntimeException e) {
            pattern = Pattern.compile("^[A-Za-z0-9_가-힣]{2,16}$");
        }

        String prefix = c.getString("auth.commands.prefix", "/").trim();
        if (prefix.isEmpty()) prefix = "/";

        return new AuthSettings(
                c.getBoolean("auth.enabled", true),
                c.getBoolean("auth.bypass-ops", false),
                useUserName,
                c.getBoolean("auth.rename.minecraft", true),
                c.getBoolean("auth.rename.discord", true),
                c.getString("auth.uuid-mode", "auto").toLowerCase(Locale.ROOT),
                pattern,
                Math.max(0, c.getInt("auth.max-per-discord", 1)),
                c.getString("auth.discord.token", "").trim(),
                c.getString("auth.discord.guild-id", "").trim(),
                c.getString("auth.discord.command-channel-id", "").trim(),
                c.getString("auth.discord.log-channel-id", "").trim(),
                List.copyOf(c.getStringList("auth.discord.register-role-ids")),
                List.copyOf(c.getStringList("auth.discord.admin-role-ids")),
                c.getString("auth.discord.registered-role-id", "").trim(),
                c.getString("auth.discord.face-url", "https://mc-heads.net/avatar/{uuid}/128"),
                prefix,
                Map.copyOf(commands),
                Map.copyOf(messages),
                EvaluationSettings.load(c));
    }

    private static CommandFormat parse(Action action, String raw, boolean useUserName) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.trim().split("\\s+");
        var args = new java.util.ArrayList<String>();
        for (int i = 1; i < parts.length; i++) {
            if (parts[i].equals("{minecraft}")) args.add("minecraft");
            else if (parts[i].equals("{username}")) args.add("username");
            else return null;
        }
        // 필수 인수 검사 (형식이 잘못되면 기본값 사용)
        switch (action) {
            case REGISTER -> {
                if (!useUserName) args.remove("username");
                if (args.stream().filter("minecraft"::equals).count() != 1) return null;
                if (useUserName && args.stream().filter("username"::equals).count() != 1) return null;
            }
            case DELETE, BLOCK, UNBLOCK -> {
                if (!args.equals(List.of("username"))) return null;
            }
            case STOP, START -> {
                if (!args.isEmpty()) return null;
            }
        }
        return new CommandFormat(parts[0].toLowerCase(Locale.ROOT), List.copyOf(args));
    }
}
