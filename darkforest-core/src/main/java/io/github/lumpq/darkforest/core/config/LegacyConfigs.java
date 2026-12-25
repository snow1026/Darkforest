package io.github.lumpq.darkforest.core.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 기능마다 여러 파일로 나뉘어 있던 예전 설정을 지금의 묶음 파일로 옮깁니다. 값과 주석을 그대로 이어 붙이며,
 * 예전 파일은 지우지 않고 {@code old-config/<시각>} 폴더로 옮깁니다. 이미 옮긴 서버에서는 아무 일도 하지 않습니다.
 */
public final class LegacyConfigs {
    /** @param parent 새 파일에서 들어갈 위치. 비어 있으면 최상위 */
    private record Part(String path, String parent) {}

    private static final List<String> ATTRIBUTES = List.of("armor", "attack-speed", "damage-boost", "max-health", "mining-efficiency", "move-speed", "projectile-count");
    private static final List<String> SKILLS = List.of("armor-ignore", "auto-pickup", "damage-immunity", "damage-reduction", "double-drop", "double-jump",
            "invulnerability-ignore", "life-steal", "shield-break", "shield-delete", "stun", "thorns", "thunder-strike", "unbreakable");
    private static final Map<String, List<Part>> BUNDLES = bundles();

    private final Path folder;
    private final Function<String, InputStream> resources;
    private final Logger log;

    public LegacyConfigs(Path folder, Function<String, InputStream> resources, Logger log) {
        this.folder = folder;
        this.resources = resources;
        this.log = log;
    }

    private static Map<String, List<Part>> bundles() {
        Map<String, List<Part>> bundles = new LinkedHashMap<>();
        bundles.put("config.yml", List.of(top("config.yml"), new Part("feedback.yml", "feedback"), top("enhance/logging.yml"), top("registry.yml")));
        bundles.put("world.yml", List.of(top("world.yml"), top("gamerules.yml"), top("nether.yml"), top("end.yml")));
        bundles.put("players.yml", List.of(top("auth.yml"), top("evaluation.yml"), top("avatar.yml")));
        bundles.put("team.yml", List.of(top("family.yml"), top("game.yml")));
        bundles.put("pylon.yml", List.of(top("pylon.yml"), top("pylon-menu.yml")));
        bundles.put("items.yml", List.of(top("items.yml"), new Part("costs.yml", "costs")));
        bundles.put("enhance.yml", List.of(top("enhance/enhance.yml"), top("enhance/presentation.yml"), top("enhance/gui.yml"), top("enhance/feedback.yml")));
        List<Part> abilities = new ArrayList<>();
        for (String id : ATTRIBUTES) abilities.add(new Part("enhance/attributes/" + id + ".yml", "attributes." + id));
        for (String id : SKILLS) abilities.add(new Part("enhance/skills/" + id + ".yml", "skills." + id));
        bundles.put("abilities.yml", abilities);
        bundles.put("enchant.yml", List.of(top("enchant/enchant.yml"), top("enchant/display.yml"), top("enchant/gui.yml"), top("enchant/feedback.yml")));
        return bundles;
    }

    private static Part top(String path) { return new Part(path, ""); }

    /** @return 새로 만든 묶음 파일. 옮길 것이 없으면 빈 목록 */
    public List<String> migrate() throws IOException {
        Path backup = folder.resolve("old-config").resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        List<String> made = new ArrayList<>();
        for (Map.Entry<String, List<Part>> bundle : BUNDLES.entrySet()) {
            String target = bundle.getKey();
            List<Part> old = new ArrayList<>(bundle.getValue().stream().filter(part -> !part.path().equals(target) && Files.isRegularFile(folder.resolve(part.path()))).toList());
            if (old.isEmpty()) continue;
            if (Files.isRegularFile(folder.resolve(target))) {
                if (target.equals("abilities.yml")) { // 능력마다 나뉘어 있어 어느 쪽이 최신인지 알 수 없음
                    log.warning(target + " 이(가) 이미 있어 예전 파일을 읽지 않습니다: " + String.join(", ", old.stream().map(Part::path).toList()));
                    continue;
                }
                old.addFirst(top(target)); // 이름이 같은 파일은 겹치지 않는 부분만 남김
            }
            String text = combine(target, old);
            for (Part part : old) {
                Path copy = backup.resolve(part.path());
                Files.createDirectories(copy.getParent());
                Files.copy(folder.resolve(part.path()), copy);
            }
            Path temporary = folder.resolve(target + ".tmp");
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            Files.move(temporary, folder.resolve(target), StandardCopyOption.REPLACE_EXISTING);
            for (Part part : old) if (!part.path().equals(target)) Files.delete(folder.resolve(part.path()));
            made.add(target);
        }
        if (!made.isEmpty()) {
            for (String empty : List.of("enhance/attributes", "enhance/skills", "enhance", "enchant")) deleteIfEmpty(folder.resolve(empty));
            log.info("설정 파일을 기능별 묶음으로 옮겼습니다: " + String.join(", ", made) + ". 예전 파일은 " + folder.relativize(backup) + " 에 있습니다.");
        }
        return made;
    }

    private String combine(String target, List<Part> parts) throws IOException {
        Set<String> replaced = new HashSet<>();
        Map<Part, String> bodies = new LinkedHashMap<>();
        for (Part part : parts) {
            String body = Files.readString(folder.resolve(part.path()), StandardCharsets.UTF_8).replace("\uFEFF", "").replace("\r\n", "\n").stripTrailing();
            if (parse(body) == null) {
                log.severe(part.path() + " 의 문법이 잘못되어 이 파일의 설정은 기본값으로 바꿨습니다. old-config 폴더의 파일을 고친 뒤 " + target + " 에 옮겨 적으세요.");
                continue;
            }
            if (part.path().equals("end.yml")) body = body.replaceFirst("(?m)^messages:", "end-messages:");
            body = body.lines().map(line -> line.stripLeading().startsWith("#") ? renamed(line) : line).collect(Collectors.joining("\n"));
            bodies.put(part, body);
            if (!part.path().equals(target)) replaced.addAll(part.parent().isEmpty() ? parse(body).getKeys(false) : Set.of(part.parent().split("\\.")[0]));
        }
        StringBuilder text = new StringBuilder();
        String group = "";
        for (Map.Entry<Part, String> entry : bodies.entrySet()) {
            Part part = entry.getKey();
            String body = entry.getValue();
            if (part.path().equals(target)) for (String root : replaced) body = body.replaceAll("(?m)^" + Pattern.quote(root) + ":.*(?:\\n(?:[ \\t].*)?$)*\\n?", "");
            if (!text.isEmpty()) text.append("\n\n");
            String[] parents = part.parent().isEmpty() ? new String[0] : part.parent().split("\\.");
            String indent = "";
            for (int depth = 0; depth < parents.length; depth++) {
                boolean last = depth == parents.length - 1;
                if (last || !parents[depth].equals(group)) text.append(indent).append(parents[depth]).append(":\n");
                if (!last) group = parents[depth];
                indent += "  ";
            }
            text.append(indent.isEmpty() ? body : body.replaceAll("(?m)^(?=.)", indent));
        }
        YamlConfiguration merged = parse(text.toString());
        if (merged == null) throw new IOException(target + " 로 합친 설정의 문법이 올바르지 않습니다. 예전 파일은 바꾸지 않았습니다.");
        // 예전 파일이 빠져 있던 부분은 기본값으로 채움
        try (InputStream input = resources.apply(target)) {
            if (input != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8));
                for (String root : defaults.getKeys(false)) {
                    if (merged.isSet(root)) continue;
                    YamlConfiguration single = new YamlConfiguration();
                    Configs.copy(defaults, single, root);
                    text.append("\n\n").append(single.saveToString().stripTrailing());
                }
            }
        }
        return text.append('\n').toString();
    }

    /** 주석에 적힌 예전 파일 이름을 새 이름으로 바꿈 */
    private static String renamed(String comment) {
        for (Map.Entry<String, List<Part>> bundle : BUNDLES.entrySet()) {
            for (Part part : bundle.getValue()) {
                if (!part.path().equals(bundle.getKey())) comment = comment.replaceAll("(?<![\\w/-])" + Pattern.quote(part.path()) + "(?!\\w)", bundle.getKey());
            }
        }
        return comment;
    }

    private static YamlConfiguration parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
            return yaml;
        } catch (InvalidConfigurationException e) {
            return null;
        }
    }

    private static void deleteIfEmpty(Path directory) throws IOException {
        try {
            Files.delete(directory);
        } catch (NoSuchFileException | DirectoryNotEmptyException ignored) { }
    }
}
