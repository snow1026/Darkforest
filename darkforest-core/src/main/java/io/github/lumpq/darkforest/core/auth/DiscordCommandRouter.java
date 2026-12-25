package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyService;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Discord의 가문 명령어를 FamilyService로 연결합니다. 명령어 이름은 team.yml의 discord.commands에서 바꿉니다. */
public final class DiscordCommandRouter {
    /** 옵션. 이름이 ?로 끝나면 생략 가능 */
    private enum Action {
        CREATE("create", "생성", "가문을 만들고 선택한 사용자를 리더로 지정합니다", "가문이름", "리더?"),
        REMOVE("remove", "삭제", "가문을 삭제합니다", "가문이름"),
        MERGE("merge", "합병", "두 가문을 합칩니다. 우선순위 가문이 남습니다", "가문이름", "상대가문", "우선순위?"),
        MEMBER("member", "멤버", "사용자를 멤버로 추가합니다. 리더를 지정하면 멤버로 강등합니다", "가문이름", "사용자"),
        LEADER("leader", "리더", "리더가 없는 가문에 리더를 지정합니다", "가문이름", "사용자"),
        KICK("kick", "추방", "멤버를 가문에서 추방합니다", "가문이름", "사용자"),
        LIST("list", "목록", "가문 목록을 표시합니다"),
        INFO("info", "정보", "가문 정보를 표시합니다", "가문이름"),
        PREFIX("prefix", "접두사", "이름 앞에 붙는 MiniMessage 문자열을 설정합니다", "가문이름", "내용"),
        DESCRIPTION("description", "소개", "가문 소개를 설정합니다", "가문이름", "내용"),
        MAX_MEMBERS("max-members", "최대인원", "가문 최대 인원을 설정합니다. 0은 무제한입니다", "가문이름", "인원");

        private final String key;
        private final String defaultName;
        private final String description;
        private final List<String> options;

        Action(String key, String defaultName, String description, String... options) {
            this.key = key;
            this.defaultName = defaultName;
            this.description = description;
            this.options = List.of(options);
        }
    }

    private static final Map<String, String> OPTION_HELP = Map.of(
            "가문이름", "가문 이름", "리더", "리더로 지정할 등록 이름 (선택)", "상대가문", "합칠 다른 가문",
            "우선순위", "남길 가문. 비우면 첫 번째 가문", "사용자", "등록 이름(userName)", "내용", "설정할 내용", "인원", "최대 인원");

    private final DarkforestImpl darkforest;
    private final AuthSettings settings;
    private final Consumer<Runnable> async;
    private final Predicate<Member> isAdmin;
    private final String root;
    private final Map<Action, String> names = new EnumMap<>(Action.class);

    /** @param commands team.yml의 discord.commands. 없으면 기본 한국어 이름 */
    public DiscordCommandRouter(DarkforestImpl darkforest, AuthSettings settings, ConfigurationSection commands,
                                Consumer<Runnable> async, Predicate<Member> isAdmin) {
        this.darkforest = darkforest;
        this.settings = settings;
        this.async = async;
        this.isAdmin = isAdmin;
        root = name(commands, "root", "가문");
        for (Action action : Action.values()) names.put(action, name(commands, action.key, action.defaultName));
    }

    private static String name(ConfigurationSection section, String key, String fallback) {
        String value = section == null ? null : section.getString(key);
        value = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return value.matches("[\\p{L}\\p{N}_-]{1,32}") ? value : fallback; // Discord가 허용하는 이름
    }

    /** 최상위 명령어 이름 */
    public String root() { return root; }

    public SlashCommandData familyCommand() {
        SlashCommandData command = Commands.slash(root, "가문 관리 명령어");
        for (Action action : Action.values()) {
            SubcommandData sub = new SubcommandData(names.get(action), action.description);
            for (String raw : action.options) {
                String option = raw.replace("?", "");
                OptionType type = option.equals("인원") ? OptionType.INTEGER : OptionType.STRING;
                sub.addOptions(new OptionData(type, option, OPTION_HELP.get(option), !raw.endsWith("?")));
            }
            command.addSubcommands(sub);
        }
        return command;
    }

    public void handleFamilySlash(SlashCommandInteractionEvent event) {
        Member member = event.getMember();
        Action action = action(event.getSubcommandName());
        if (member == null || action == null) return;
        if (!isAdmin.test(member)) {
            event.reply(settings.message("no-permission")).setEphemeral(true).queue();
            return;
        }
        String[] args = action.options.stream().map(option -> event.getOption(option.replace("?", "")))
                .map(option -> option == null ? null : option.getAsString().trim()).toArray(String[]::new);
        event.deferReply(true).queue(hook -> async.accept(() ->
                hook.sendMessage(execute(member, action, args).message()).setEphemeral(true).queue()));
    }

    public void handleFamilyMessage(MessageReceivedEvent event, String[] parts) {
        var message = event.getMessage();
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin.test(member)) {
            message.reply(settings.message("no-permission")).mentionRepliedUser(false).queue();
            return;
        }
        Action action = parts.length > 1 ? action(parts[1]) : null;
        String[] args = action == null ? null : arguments(action, Arrays.copyOfRange(parts, 2, parts.length));
        if (args == null) {
            message.reply(action == null ? usage() : "사용법: " + usage(action)).mentionRepliedUser(false).queue();
            return;
        }
        async.accept(() -> message.reply(execute(member, action, args).message()).mentionRepliedUser(false).queue());
    }

    /** 마지막 "내용"은 공백을 포함함. 개수가 맞지 않으면 null */
    private static String[] arguments(Action action, String[] words) {
        String[] args = new String[action.options.size()];
        boolean text = action.options.contains("내용");
        long required = action.options.stream().filter(option -> !option.endsWith("?")).count();
        if (words.length < required || (!text && words.length > args.length)) return null;
        for (int i = 0; i < args.length && i < words.length; i++) {
            args[i] = text && i == args.length - 1 ? String.join(" ", Arrays.copyOfRange(words, i, words.length)) : words[i];
        }
        return args;
    }

    private Action action(String name) {
        if (name == null) return null;
        for (Map.Entry<Action, String> entry : names.entrySet()) if (entry.getValue().equalsIgnoreCase(name)) return entry.getKey();
        return null;
    }

    private String usage(Action action) {
        StringBuilder out = new StringBuilder(settings.prefix()).append(root).append(' ').append(names.get(action));
        for (String option : action.options) out.append(option.endsWith("?") ? " [" : " <").append(option.replace("?", "")).append(option.endsWith("?") ? "]" : ">");
        return out.toString();
    }

    private String usage() {
        StringBuilder out = new StringBuilder("가문 명령어 사용법");
        for (Action action : Action.values()) out.append('\n').append(usage(action));
        return out.toString();
    }

    private FamilyService.Result execute(Member member, Action action, String[] args) {
        FamilyService families = darkforest.familyService();
        if (families == null) return new FamilyService.Result(false, "가문 서비스를 사용할 수 없습니다.");
        if (action != Action.LIST && action != Action.INFO) darkforest.audit().add(io.github.lumpq.darkforest.core.admin.AuditLog.Type.DISCORD, "Discord: " + member.getUser().getName(),
                root + " " + names.get(action) + " " + String.join(" ", Arrays.stream(args).filter(java.util.Objects::nonNull).toList()));
        return switch (action) {
            case CREATE -> families.create(args[0], args[1]);
            case REMOVE -> families.remove(args[0]);
            case MERGE -> families.merge(args[0], args[1], args[2]);
            case MEMBER -> families.addMember(args[0], args[1]);
            case LEADER -> families.setLeader(args[0], args[1]);
            case KICK -> families.removeMember(args[0], args[1]);
            case LIST -> families.listFamilies();
            case INFO -> families.info(args[0]);
            case PREFIX -> families.setPrefix(args[0], args[1]);
            case DESCRIPTION -> families.setDescription(args[0], args[1]);
            case MAX_MEMBERS -> {
                try {
                    yield families.setMaxMembers(args[0], Integer.parseInt(args[1]));
                } catch (NumberFormatException e) {
                    yield new FamilyService.Result(false, "최대 인원은 0 이상의 정수로 입력하세요.");
                }
            }
        };
    }
}
