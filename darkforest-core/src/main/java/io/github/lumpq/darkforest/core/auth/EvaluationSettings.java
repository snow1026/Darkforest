package io.github.lumpq.darkforest.core.auth;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;
import java.util.regex.Pattern;

record EvaluationSettings(
        boolean enabled,
        String commandName,
        String cancelCommandName,
        String categoryName,
        String channelName,
        String resultChannelId,
        String introduction,
        String targetTitle,
        String targetDescription,
        String question,
        String button,
        String completed,
        String noTargets,
        String saved,
        String resultsCompleted,
        String resultScore,
        String resultUnrated,
        List<Criterion> criteria
) {
    private static final Pattern COMMAND_NAME = Pattern.compile("^[\\p{L}\\p{N}_-]{1,32}$");

    record Criterion(String key, String name) {}

    EvaluationSettings {
        criteria = List.copyOf(criteria);
    }

    static EvaluationSettings load(FileConfiguration config) {
        String commandName = string(config, "evaluation.discord.command", "평가시작").trim();
        if (!COMMAND_NAME.matcher(commandName).matches()) commandName = "평가시작";
        String cancelCommandName = string(config, "evaluation.discord.cancel-command", "평가취소").trim();
        if (!COMMAND_NAME.matcher(cancelCommandName).matches() || cancelCommandName.equals(commandName)) {
            cancelCommandName = commandName.equals("평가취소") ? "평가중단" : "평가취소";
        }
        return new EvaluationSettings(
                config.getBoolean("evaluation.enabled", true),
                commandName,
                cancelCommandName,
                string(config, "evaluation.discord.category-name", "유저평가"),
                string(config, "evaluation.discord.channel-name", "유저평가-{username}"),
                string(config, "evaluation.discord.result-channel-id", "").trim(),
                string(config, "evaluation.messages.introduction", "안녕하세요 {username}님! 팀 뽑기를 위해 유저 평가를 진행해야 합니다.\n점수는 5점 만점이며 익명으로 진행됩니다.\n각 항목에서 대상 유저의 능력치를 평가해 주세요!"),
                string(config, "evaluation.messages.target-title", "{targetName}"),
                string(config, "evaluation.messages.target-description", "마인크래프트 이름: {minecraftName}"),
                string(config, "evaluation.messages.question", "{targetName}님의 {criterion}을 평가해 주세요!"),
                string(config, "evaluation.messages.button", "⭐ {score}점"),
                string(config, "evaluation.messages.completed", "모든 대상의 평가가 완료되었습니다. 감사합니다!"),
                string(config, "evaluation.messages.no-targets", "평가할 대상이 없습니다."),
                string(config, "evaluation.messages.saved", "평가가 저장되었습니다."),
                string(config, "evaluation.messages.results-completed", "투표가 완료되었습니다. 최종 유저 평가 결과입니다."),
                string(config, "evaluation.messages.result-score", "{criterion} : 별{score}개"),
                string(config, "evaluation.messages.result-unrated", "{criterion} : 평가 없음"),
                List.of(
                        new Criterion("health", string(config, "evaluation.criteria.health", "체력")),
                        new Criterion("attack", string(config, "evaluation.criteria.attack", "공격력")),
                        new Criterion("intelligence", string(config, "evaluation.criteria.intelligence", "지능")),
                        new Criterion("humor", string(config, "evaluation.criteria.humor", "예능감"))
                )
        );
    }

    private static String string(FileConfiguration config, String path, String fallback) {
        String value = config.getString(path, fallback);
        return value == null ? fallback : value;
    }
}
