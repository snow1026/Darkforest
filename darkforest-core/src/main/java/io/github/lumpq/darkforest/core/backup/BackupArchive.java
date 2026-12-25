package io.github.lumpq.darkforest.core.backup;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** backups 폴더의 압축 파일을 만들고, 나열하고, 되돌립니다. Bukkit에 의존하지 않습니다. */
public final class BackupArchive {
    /** 게임 데이터가 들어 있는 폴더와 파일 */
    private static final List<String> DATA = List.of("family", "info", "pylon", "game", "evaluation", "data.yml");
    /** 접속 종료 아바타. 되돌리면 그사이 접속한 사람의 인벤토리가 복사되거나 사라지므로 복원하지 않음 */
    private static final String AVATARS = "info/avatars";
    private static final Pattern NAME = Pattern.compile("[a-z]+-\\d{8}-\\d{6}(-\\d+)?\\.zip");
    private static final Set<String> SKIPPED = Set.of("tmp");

    public record Entry(String name, long size, LocalDateTime time) {
        public String kind() { return name.substring(0, name.indexOf('-')); }
    }

    private final Path folder;
    private final Path backups;
    private final Path marker;
    /** 복원하는 동안만 있는 폴더. new: 넣을 파일, old: 원래 파일, files.txt: 넣을 파일 이름. files.txt가 남아 있으면 복원이 끝나지 않은 것 */
    private final Path work;

    public BackupArchive(Path folder) {
        this.folder = folder.toAbsolutePath().normalize();
        this.backups = this.folder.resolve("backups");
        this.marker = backups.resolve("restore.txt");
        this.work = backups.resolve("restoring");
    }

    // ------------------------------------------------------------ 만들기
    public synchronized Entry create(String kind) throws IOException {
        Files.createDirectories(backups);
        String stamp = kind + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path target = backups.resolve(stamp + ".zip");
        for (int i = 2; Files.exists(target); i++) target = backups.resolve(stamp + "-" + i + ".zip");
        Path temporary = backups.resolve(target.getFileName() + ".tmp");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary), StandardCharsets.UTF_8)) {
            for (Path file : files()) {
                byte[] bytes;
                try {
                    bytes = Files.readAllBytes(file);
                } catch (NoSuchFileException e) {
                    continue; // 그사이 지워진 파일
                }
                zip.putNextEntry(new ZipEntry(relative(file)));
                zip.write(bytes);
                zip.closeEntry();
            }
        }
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        return entry(target);
    }

    private String relative(Path file) { return folder.relativize(file).toString().replace('\\', '/'); }

    private List<Path> files() throws IOException {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> top = Files.list(folder)) {
            for (Path path : top.toList()) {
                String name = path.getFileName().toString();
                if (Files.isRegularFile(path) && name.endsWith(".yml")) out.add(path);
                else if (Files.isDirectory(path) && (DATA.contains(name) || name.equals("enhance"))) {
                    try (Stream<Path> inside = Files.walk(path)) {
                        inside.filter(Files::isRegularFile).filter(file -> !SKIPPED.contains(extension(file))).forEach(out::add);
                    }
                }
            }
        }
        return out;
    }

    private static String extension(Path file) {
        String name = file.getFileName().toString();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    // ------------------------------------------------------------ 목록
    private static Entry entry(Path file) throws IOException {
        String name = file.getFileName().toString();
        String[] parts = name.replace(".zip", "").split("-");
        return new Entry(name, Files.size(file), LocalDateTime.parse(parts[1] + parts[2], DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
    }

    /** 최근 순서 */
    public List<Entry> list() throws IOException {
        if (!Files.isDirectory(backups)) return List.of();
        List<Entry> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(backups)) {
            for (Path file : files.filter(path -> NAME.matcher(path.getFileName().toString()).matches()).toList()) out.add(entry(file));
        }
        out.sort(Comparator.comparing(Entry::time).thenComparing(Entry::name).reversed());
        return out;
    }

    public void prune(String kind, int keep) throws IOException {
        List<Entry> old = list().stream().filter(entry -> entry.kind().equals(kind)).skip(keep).toList();
        String reserved = scheduled();
        for (Entry entry : old) if (!entry.name().equals(reserved)) Files.deleteIfExists(backups.resolve(entry.name()));
    }

    public boolean delete(String name) throws IOException { return Files.deleteIfExists(file(name)); }

    private Path file(String name) throws IOException {
        if (!NAME.matcher(name).matches() || !Files.isRegularFile(backups.resolve(name))) throw new IOException("백업을 찾을 수 없습니다: " + name);
        return backups.resolve(name);
    }

    // ------------------------------------------------------------ 복원
    public void schedule(String name, boolean configs) throws IOException {
        try (ZipFile zip = new ZipFile(file(name).toFile(), StandardCharsets.UTF_8)) { // 열 수 있는 파일인지 미리 확인
            if (zip.size() == 0) throw new IOException("비어 있는 백업입니다: " + name);
        }
        Files.writeString(marker, name + "\n" + (configs ? "all" : "data") + "\n", StandardCharsets.UTF_8);
    }

    public boolean cancel() throws IOException { return Files.deleteIfExists(marker); }

    public String scheduled() {
        try {
            return Files.exists(marker) ? Files.readAllLines(marker, StandardCharsets.UTF_8).getFirst().trim() : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** 원래 데이터로 되돌리지 못해 일부만 바뀐 상태로 남음 */
    public static final class BrokenRestoreException extends IOException {
        BrokenRestoreException(Throwable cause) { super("복원하다 만 데이터를 원래대로 되돌리지 못했습니다.", cause); }
    }

    /**
     * 예약한 백업으로 바꿉니다. 도중에 실패하면 원래 데이터로 되돌린 뒤 예외를 던집니다.
     *
     * @return 복원하기 전의 데이터를 담은 백업
     */
    public synchronized Entry applyScheduled() throws IOException {
        List<String> lines = Files.readAllLines(marker, StandardCharsets.UTF_8);
        boolean configs = lines.size() > 1 && lines.get(1).trim().equals("all");
        // 압축 파일을 모두 읽을 수 있는 것을 확인한 뒤에만 지금 데이터를 건드림
        Map<Path, byte[]> restored = read(file(lines.getFirst().trim()), configs);
        recover();
        Entry safety = create("restore");
        try {
            replace(restored);
        } catch (IOException | RuntimeException e) {
            try {
                recover();
            } catch (BrokenRestoreException broken) {
                broken.addSuppressed(e);
                throw broken;
            }
            throw e;
        }
        cancel();
        return safety;
    }

    private void replace(Map<Path, byte[]> restored) throws IOException {
        if (Files.exists(work)) throw new IOException("지난번 복원 작업 폴더를 지우지 못했습니다. backups/restoring 을 지운 뒤 다시 시도하세요.");
        // 용량이 부족하면 여기서 실패하므로 지금 데이터는 그대로 남음
        for (Map.Entry<Path, byte[]> file : restored.entrySet()) {
            Path staged = work.resolve("new").resolve(relative(file.getKey()));
            Files.createDirectories(staged.getParent());
            Files.write(staged, file.getValue());
        }
        Set<Path> current = new LinkedHashSet<>();
        for (String root : DATA) current.addAll(data(folder.resolve(root)));
        for (Path target : restored.keySet()) if (Files.isRegularFile(target)) current.add(target);
        Files.write(work.resolve("files.txt"), restored.keySet().stream().map(this::relative).toList(), StandardCharsets.UTF_8);
        Files.createDirectories(work.resolve("old")); // 여기부터 지금 데이터를 바꿈
        for (Path file : current) move(file, work.resolve("old").resolve(relative(file)));
        for (Path target : restored.keySet()) move(work.resolve("new").resolve(relative(target)), target);
        Files.delete(work.resolve("files.txt")); // 끝났음을 표시
        cleanUp();
    }

    private static void move(Path from, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * 끝나지 않은 복원을 원래 데이터로 되돌립니다. 복원 도중 서버가 꺼졌을 때도 다시 켜면 되돌릴 수 있습니다.
     *
     * @return 되돌린 것이 있으면 true
     */
    public synchronized boolean recover() throws BrokenRestoreException {
        Path old = work.resolve("old");
        Path names = work.resolve("files.txt");
        boolean unfinished = Files.exists(names) && Files.isDirectory(old);
        try {
            if (unfinished) {
                for (String name : Files.readAllLines(names, StandardCharsets.UTF_8)) {
                    // new에 없으면 이미 옮긴 파일
                    if (!Files.exists(work.resolve("new").resolve(name)) && Files.isRegularFile(folder.resolve(name))) move(folder.resolve(name), work.resolve("new").resolve(name));
                }
                for (Path file : data(old)) move(file, folder.resolve(old.relativize(file)));
                Files.delete(names);
            }
        } catch (IOException | RuntimeException e) {
            throw new BrokenRestoreException(e);
        }
        cleanUp();
        return unfinished;
    }

    /** 남은 작업 파일은 데이터에 영향을 주지 않으므로 지우지 못해도 다음에 다시 시도 */
    private void cleanUp() {
        if (!Files.exists(work)) return;
        try (Stream<Path> files = Files.walk(work)) {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        } catch (IOException | UncheckedIOException ignored) { }
    }

    /** 백업에서 이름이 맞는 파일만 읽음. 이름은 "family/늑대.json" 형식 */
    public Map<String, byte[]> entries(String name, java.util.function.Predicate<String> wanted) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        try (ZipFile zip = new ZipFile(file(name).toFile(), StandardCharsets.UTF_8)) {
            for (ZipEntry entry : zip.stream().filter(entry -> !entry.isDirectory() && wanted.test(entry.getName())).toList()) {
                try (InputStream input = zip.getInputStream(entry)) {
                    out.put(entry.getName(), input.readAllBytes());
                }
            }
        }
        return out;
    }

    private Map<Path, byte[]> read(Path source, boolean configs) throws IOException {
        Map<Path, byte[]> out = new HashMap<>();
        try (ZipFile zip = new ZipFile(source.toFile(), StandardCharsets.UTF_8)) {
            for (ZipEntry entry : zip.stream().filter(entry -> !entry.isDirectory()).toList()) {
                String name = entry.getName();
                Path target = folder.resolve(name).normalize();
                if (!target.startsWith(folder)) throw new IOException("잘못된 경로가 들어 있는 백업입니다: " + name);
                String root = name.contains("/") ? name.substring(0, name.indexOf('/')) : name;
                if (name.startsWith(AVATARS + "/") || !(DATA.contains(root) || configs && (name.endsWith(".yml")))) continue;
                try (InputStream input = zip.getInputStream(entry)) {
                    out.put(target, input.readAllBytes());
                }
            }
        }
        if (out.isEmpty()) throw new IOException("복원할 데이터가 없는 백업입니다.");
        return out;
    }

    private List<Path> data(Path root) throws IOException {
        if (!Files.exists(root)) return List.of();
        Path avatars = folder.resolve(AVATARS);
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).filter(file -> !file.startsWith(avatars)).toList();
        }
    }
}
