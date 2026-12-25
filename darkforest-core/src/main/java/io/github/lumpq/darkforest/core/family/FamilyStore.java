package io.github.lumpq.darkforest.core.family;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Stores one family per plugins/Darkforest/family/<familyName>.json file. */
public final class FamilyStore {
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9가-힣_-]{1,32}");

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path directory;
    private final Logger logger;
    private final Map<String, FamilyData> families = new LinkedHashMap<>();
    private boolean broken;

    public FamilyStore(File dataFolder, Logger logger) {
        this.directory = dataFolder.toPath().resolve("family");
        this.logger = logger;
    }

    public synchronized void load() {
        families.clear();
        broken = false;
        try {
            Files.createDirectories(directory);
            try (Stream<Path> paths = Files.list(directory)) {
                paths.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .forEach(this::loadFile);
            }
        } catch (IOException e) {
            broken = true;
            logger.severe("family 디렉터리를 읽지 못해 가문 변경을 막습니다: " + e.getMessage());
        }
    }

    private void loadFile(Path path) {
        try {
            FamilyData family = gson.fromJson(Files.readString(path, StandardCharsets.UTF_8), FamilyData.class);
            if (family == null || !isValidName(family.familyName())) {
                broken = true;
                logger.warning("잘못된 가문 파일: " + path.getFileName());
                return;
            }
            String fileName = path.getFileName().toString();
            if (!fileName.equalsIgnoreCase(family.familyName() + ".json")) {
                broken = true;
                logger.warning("파일 이름과 가문 이름이 일치하지 않습니다: " + path.getFileName());
                return;
            }
            if (families.putIfAbsent(key(family.familyName()), family) != null) {
                broken = true;
                logger.warning("대소문자만 다른 중복 가문 파일: " + path.getFileName());
            }
        } catch (Exception e) {
            broken = true;
            logger.warning("가문 파일을 읽지 못했습니다 (" + path.getFileName() + "): " + e.getMessage());
        }
    }

    public synchronized FamilyData byName(String familyName) {
        return familyName == null ? null : families.get(key(familyName));
    }

    public synchronized FamilyData containing(String userName) {
        if (userName == null) return null;
        return families.values().stream().filter(family -> family.contains(userName)).findFirst().orElse(null);
    }

    public synchronized List<FamilyData> all() {
        return families.values().stream().sorted(Comparator.comparing(FamilyData::familyName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public synchronized void create(FamilyData family) throws IOException {
        checkWritable();
        validateName(family.familyName());
        String key = key(family.familyName());
        if (families.containsKey(key)) throw new IOException("이미 존재하는 가문입니다.");
        write(family);
        families.put(key, family);
    }

    public synchronized void save(FamilyData family) throws IOException {
        checkWritable();
        validateName(family.familyName());
        if (!families.containsKey(key(family.familyName()))) throw new IOException("가문을 찾을 수 없습니다.");
        write(family);
        families.put(key(family.familyName()), family);
    }

    public synchronized FamilyData delete(String familyName) throws IOException {
        checkWritable();
        FamilyData family = byName(familyName);
        if (family == null) return null;
        Files.deleteIfExists(directory.resolve(family.familyName() + ".json"));
        families.remove(key(familyName));
        return family;
    }

    public static boolean isValidName(String name) {
        return name != null && SAFE_NAME.matcher(name).matches();
    }

    private void write(FamilyData family) throws IOException {
        Files.createDirectories(directory);
        Path target = directory.resolve(family.familyName() + ".json");
        Path temp = directory.resolve(family.familyName() + ".json.tmp");
        Files.writeString(temp, gson.toJson(family), StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void checkWritable() throws IOException {
        if (broken) throw new IOException("가문 저장소에 접근할 수 없습니다. 디렉터리 상태를 확인한 뒤 리로드하세요.");
    }

    private static void validateName(String name) throws IOException {
        if (!isValidName(name)) throw new IOException("가문 이름은 한글/영문/숫자/밑줄/하이픈 1~32자로 입력하세요.");
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
