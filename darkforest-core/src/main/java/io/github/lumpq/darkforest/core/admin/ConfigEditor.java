package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.config.Configs;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * yml 파일의 모든 값을 경로로 읽고 바꿉니다. 경로의 각 단계는 항목 이름(String)이나 목록의 순서(Integer)이며,
 * 파일의 주석은 저장해도 유지됩니다. 서버를 다시 읽는 일은 하지 않습니다.
 */
final class ConfigEditor {
    /** 이름에 점이 들어간 항목도 다루기 위해 쓰는 구분 문자 */
    private static final char SEPARATOR = '\u001f';

    /** 읽은 파일. own은 서버의 파일, defaults는 JAR의 기본 파일 */
    static final class Doc {
        private final YamlConfiguration own;
        private final YamlConfiguration defaults;

        Doc(YamlConfiguration own, YamlConfiguration defaults) {
            this.own = own;
            this.defaults = defaults;
        }

        // -------------------------------------------------------- 읽기
        private static Object walk(Object root, List<Object> path) {
            Object current = root;
            for (Object step : path) {
                current = switch (current) {
                    case ConfigurationSection section when step instanceof String key -> section.get(key);
                    case Map<?, ?> map -> map.get(step);
                    case List<?> list when step instanceof Integer index -> index >= 0 && index < list.size() ? list.get(index) : null;
                    case null, default -> null;
                };
            }
            return current;
        }

        /** 파일에 없으면 기본값 */
        Object value(List<Object> path) {
            Object value = walk(own, path);
            return value == null ? walk(defaults, path) : value;
        }

        Object defaultValue(List<Object> path) { return walk(defaults, path); }
        boolean isDefault(List<Object> path) { return walk(own, path) == null; }

        /** 하위 항목의 이름이나 순서. 값이면 빈 목록 */
        List<Object> children(List<Object> path) {
            Object value = value(path);
            if (value instanceof List<?> list) {
                List<Object> indexes = new ArrayList<>();
                for (int i = 0; i < list.size(); i++) indexes.add(i);
                return indexes;
            }
            Set<Object> keys = new LinkedHashSet<>();
            boolean insideList = path.stream().anyMatch(Integer.class::isInstance);
            if (!insideList) keys.addAll(keys(walk(defaults, path)));
            keys.addAll(keys(value));
            return new ArrayList<>(keys);
        }

        private static List<Object> keys(Object value) {
            if (value instanceof ConfigurationSection section) return new ArrayList<>(section.getKeys(false));
            return value instanceof Map<?, ?> map ? new ArrayList<>(map.keySet()) : List.of();
        }

        /** 항목 위와 옆에 적힌 주석 */
        List<String> comments(List<Object> path) {
            if (path.isEmpty() || path.stream().anyMatch(Integer.class::isInstance)) return List.of();
            String key = join(path);
            YamlConfiguration source = own.isSet(key) && !(own.getComments(key).isEmpty() && own.getInlineComments(key).isEmpty()) ? own : defaults;
            List<String> out = new ArrayList<>();
            for (String line : source.getComments(key)) {
                if (line == null) out.clear(); // 빈 줄 위의 주석은 다른 내용
                else if (!line.contains("====") && !line.contains("----")) out.add(line.strip());
            }
            for (String line : source.getInlineComments(key)) if (line != null) out.add(line.strip());
            out.removeIf(String::isBlank);
            return out;
        }

        // -------------------------------------------------------- 쓰기
        private static String join(List<Object> path) { return String.join(String.valueOf(SEPARATOR), path.stream().map(String::valueOf).toList()); }

        /**
         * 파일에 상위 항목이 없으면 기본값 전체를 먼저 복사합니다. 일부만 적으면 나머지가 사라진 것으로 읽는 설정이 있기 때문입니다.
         */
        private void fillParents(List<Object> path) {
            for (int depth = 1; depth < path.size(); depth++) {
                List<Object> parent = path.subList(0, depth);
                if (walk(own, parent) != null) continue;
                Object value = walk(defaults, parent);
                if (value != null) put(join(parent), value);
                return;
            }
        }

        private void put(String key, Object value) {
            Object copy = copy(value);
            boolean container = copy instanceof Map<?, ?> || copy instanceof List<?>;
            YamlConfiguration source = own.isSet(key) ? own : defaults;
            List<String> above = new ArrayList<>(source.getComments(key));
            List<String> beside = new ArrayList<>(source.getInlineComments(key));
            if (copy instanceof Map<?, ?> map) own.createSection(key, map);
            else own.set(key, copy);
            if (container) { // 여러 줄로 적히는 값은 옆에 주석을 둘 수 없으므로 위로 옮김
                beside.removeIf(java.util.Objects::isNull);
                above.addAll(beside);
                beside = List.of();
            }
            own.setComments(key, above);
            own.setInlineComments(key, beside);
        }

        void set(List<Object> path, Object value) {
            fillParents(path);
            int list = listDepth(path);
            if (list < 0) {
                put(join(path), value);
                return;
            }
            // 목록은 통째로 복사해 고친 뒤 다시 넣음
            List<Object> parent = path.subList(0, list);
            Object root = copy(value(parent));
            Object holder = root;
            for (Object step : path.subList(list, path.size() - 1)) holder = holder instanceof Map<?, ?> map ? map.get(step) : ((List<?>) holder).get((Integer) step);
            insert(holder, path.getLast(), copy(value));
            put(join(parent), root);
        }

        @SuppressWarnings("unchecked")
        private static void insert(Object holder, Object step, Object value) {
            if (holder instanceof Map<?, ?> map) ((Map<Object, Object>) map).put(step, value);
            else {
                List<Object> list = (List<Object>) holder;
                int index = (Integer) step;
                if (index < list.size()) list.set(index, value);
                else list.add(value);
            }
        }

        /** 목록에서는 지우고, 그 밖에는 파일에서 빼서 기본값으로 되돌림. 기본값이 없으면 사라짐 */
        void remove(List<Object> path) {
            int list = listDepth(path);
            if (list < 0) {
                own.set(join(path), null);
                return;
            }
            fillParents(path);
            List<Object> parent = path.subList(0, list);
            Object root = copy(value(parent));
            Object holder = root;
            for (Object step : path.subList(list, path.size() - 1)) holder = holder instanceof Map<?, ?> map ? map.get(step) : ((List<?>) holder).get((Integer) step);
            if (holder instanceof Map<?, ?> map) map.remove(path.getLast());
            else ((List<?>) holder).remove((int) (Integer) path.getLast());
            put(join(parent), root);
        }

        /** 경로에서 처음 나오는 목록의 위치. 없으면 -1 */
        private static int listDepth(List<Object> path) {
            for (int i = 0; i < path.size(); i++) if (path.get(i) instanceof Integer) return i;
            return -1;
        }

        String text() { return own.saveToString(); }
    }

    /** 바꿔도 원본에 영향을 주지 않는 사본. 섹션은 Map이 됨 */
    static Object copy(Object value) {
        if (value instanceof ConfigurationSection section) return copy(section.getValues(false));
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> out = new LinkedHashMap<>();
            map.forEach((key, entry) -> out.put(key, copy(entry)));
            return out;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object entry : list) out.add(copy(entry));
            return out;
        }
        return value;
    }

    private final Path folder;
    private final Function<String, InputStream> resources;

    ConfigEditor(Path folder, Function<String, InputStream> resources) {
        this.folder = folder;
        this.resources = resources;
    }

    private static YamlConfiguration parse(String text) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator(SEPARATOR);
        yaml.loadFromString(Configs.keepComments(text));
        return yaml;
    }

    Doc load(String file) throws IOException {
        try (InputStream input = resources.apply(file)) {
            String defaults = input == null ? "" : new String(input.readAllBytes(), StandardCharsets.UTF_8);
            Path path = folder.resolve(file);
            return new Doc(parse(Files.exists(path) ? Files.readString(path, StandardCharsets.UTF_8) : defaults), parse(defaults));
        } catch (InvalidConfigurationException e) {
            throw new IOException(file + " 의 문법이 잘못되어 있습니다: " + e.getMessage(), e);
        }
    }

    /** @return 저장하기 전의 내용. 되돌릴 때 {@link #write}에 넣음 */
    String save(String file, Doc doc) throws IOException {
        String text = doc.text();
        try {
            parse(text);
        } catch (InvalidConfigurationException e) {
            throw new IOException("저장할 내용을 다시 읽을 수 없어 취소했습니다.", e);
        }
        Path path = folder.resolve(file);
        String before = Files.exists(path) ? Files.readString(path, StandardCharsets.UTF_8) : "";
        write(file, text);
        return before;
    }

    void write(String file, String text) throws IOException {
        Path path = folder.resolve(file);
        Path temporary = folder.resolve(file + ".tmp");
        Files.writeString(temporary, text, StandardCharsets.UTF_8);
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
    }
}
