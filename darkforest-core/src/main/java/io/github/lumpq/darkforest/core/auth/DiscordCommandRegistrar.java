package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/** Registers the configured slash commands when the bot becomes ready. */
final class DiscordCommandRegistrar {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final AuthSettings settings;
    private final DiscordCommandRouter commandRouter;
    private final DiscordCouncil council;

    DiscordCommandRegistrar(DarkforestImpl darkforest, AuthSettings settings, DiscordCommandRouter commandRouter, DiscordCouncil council) {
        this.council = council;
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.settings = settings;
        this.commandRouter = commandRouter;
    }

    void register(JDA jda) {
        Guild guild = jda.getGuildById(settings.guildId());
        if (guild == null) {
            plugin.getLogger().severe("봇이 guild-id 서버에 없습니다: " + settings.guildId());
            return;
        }
        if (darkforest.familyService() != null) darkforest.familyService().syncDiscordChannels();
        try {
            List<SlashCommandData> commands = new ArrayList<>();
            if (settings.slash()) {
                for (AuthSettings.Action action : AuthSettings.Action.values()) {
                    var format = settings.commands().get(action);
                    SlashCommandData data = Commands.slash(format.name(), description(action));
                    for (String arg : format.args()) {
                        if (arg.equals("minecraft")) {
                            data.addOption(OptionType.STRING, "minecraftname", "마인크래프트 닉네임", true);
                        } else {
                            data.addOption(OptionType.STRING, "username", "사용할 이름(userName)", true);
                        }
                    }
                    commands.add(data);
                }
                commands.add(commandRouter.familyCommand());
                if (council.enabled()) commands.add(council.slash());
            }
            if (settings.evaluation().enabled()) {
                commands.add(Commands.slash(settings.evaluation().commandName(), "인증 사용자 유저 평가를 시작합니다"));
                commands.add(Commands.slash(settings.evaluation().cancelCommandName(), "진행 중인 유저 평가를 취소합니다"));
            }
            // "!" 방식이면 빈 목록을 보내 이전에 만든 / 명령어를 지움
            guild.updateCommands().addCommands(commands).queue(
                    ignored -> plugin.getLogger().info("디스코드 봇 준비 완료 (" + guild.getName() + ")"),
                    error -> plugin.getLogger().severe("디스코드 명령어 등록 실패: " + error.getMessage()));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().severe("auth.commands 의 명령어 이름이 잘못되었습니다: " + e.getMessage());
        }
    }

    private static String description(AuthSettings.Action action) {
        return switch (action) {
            case REGISTER -> "마인크래프트 아바타를 등록합니다";
            case DELETE -> "[관리자] 등록을 삭제합니다";
            case BLOCK -> "[관리자] 다시 등록하지 못하게 차단합니다";
            case UNBLOCK -> "[관리자] 차단을 해제합니다";
            case STOP -> "[관리자] 모든 등록을 정지합니다";
            case START -> "[관리자] 등록을 다시 시작합니다";
        };
    }
}
