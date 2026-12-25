package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;

import java.awt.Color;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Map;

/** Builds the public result embed independently from evaluation session orchestration. */
final class EvaluationResultRenderer {
    private final AuthService auth;

    EvaluationResultRenderer(AuthService auth) {
        this.auth = auth;
    }

    MessageEmbed render(EvaluationSettings settings, String sessionId, AuthUser target) {
        AuthUser current = auth.store().byUuid(target.uniqueId());
        if (current != null) target = current;
        Map<String, String> replacements = Map.of(
                "username", target.userName(),
                "targetName", target.userName(),
                "minecraftName", target.minecraftName(),
                "criterion", "",
                "score", "");
        String title = fillTemplate(settings.targetTitle(), replacements);
        String description = fillTemplate(settings.targetDescription(), replacements);
        Map<String, Double> averages = target.evaluationAverages().getOrDefault(sessionId, Map.of());
        var lines = new ArrayList<String>();
        for (EvaluationSettings.Criterion criterion : settings.criteria()) {
            Double average = averages.get(criterion.key());
            String score = average == null ? null : formatAverage(average);
            String template = score == null ? settings.resultUnrated() : settings.resultScore();
            lines.add(fillTemplate(template, Map.of(
                    "username", target.userName(),
                    "targetName", target.userName(),
                    "minecraftName", target.minecraftName(),
                    "criterion", criterion.name(),
                    "score", score == null ? "" : score)));
        }
        String fullDescription = description.isBlank() ? String.join("\n", lines)
                : description + (lines.isEmpty() ? "" : "\n" + String.join("\n", lines));
        return new EmbedBuilder().setTitle(limitText(title, 256))
                .setDescription(limitText(fullDescription, 4096))
                .setColor(new Color(0x5865F2))
                .setThumbnail(AuthService.fill(auth.settings().faceUrl(), target))
                .build();
    }

    private static String formatAverage(double average) {
        return BigDecimal.valueOf(average).setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private static String fillTemplate(String template, Map<String, String> values) {
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return result;
    }

    private static String limitText(String value, int maxLength) {
        if (value == null) return "";
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }
}