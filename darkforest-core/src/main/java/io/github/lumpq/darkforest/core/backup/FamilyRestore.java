package io.github.lumpq.darkforest.core.backup;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/** 서버를 끄지 않고 백업에서 가문 하나만 되돌립니다. 바꾸기 전에 지금 상태를 먼저 백업합니다. */
public final class FamilyRestore {
    private static final Gson GSON = new Gson();

    private final DarkforestImpl darkforest;

    public FamilyRestore(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    /** 백업에 들어 있는 가문. 네트워크 없이 파일만 읽음 */
    public List<String> families(String backup) throws IOException {
        TreeMap<String, String> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (byte[] bytes : darkforest.backups().archive().entries(backup, name -> name.startsWith("family/") && name.endsWith(".json")).values()) {
            FamilyData family = parse(bytes);
            if (family != null) out.put(family.familyName(), family.familyName());
        }
        return List.copyOf(out.values());
    }

    private static FamilyData parse(byte[] bytes) {
        try {
            FamilyData family = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), FamilyData.class);
            return family == null || family.familyName() == null ? null : family;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** @param everything true면 구성원, 파일런, 선물, 강화까지. false면 지금 있는 파일런의 창고 내용만 */
    public CompletableFuture<FamilyService.Result> restore(String backup, String familyName, boolean everything) {
        CompletableFuture<FamilyService.Result> result = new CompletableFuture<>();
        Scheduler.runAsync(darkforest.plugin(), () -> {
            try {
                Map<String, byte[]> files = darkforest.backups().archive().entries(backup, name -> name.startsWith("family/") || name.equals("pylon/state.json") || name.startsWith("pylon/storage/"));
                FamilyData old = files.entrySet().stream().filter(entry -> entry.getKey().startsWith("family/")).map(entry -> parse(entry.getValue()))
                        .filter(family -> family != null && family.familyName().equalsIgnoreCase(familyName)).findFirst().orElse(null);
                if (old == null) {
                    result.complete(new FamilyService.Result(false, "이 백업에는 " + familyName + " 가문이 없습니다."));
                    return;
                }
                byte[] state = files.get("pylon/state.json");
                darkforest.backups().safety().whenComplete((entry, error) -> {
                    if (error != null) result.complete(new FamilyService.Result(false, "지금 상태를 먼저 백업하지 못해 되돌리지 않았습니다: " + error.getMessage()));
                    else Scheduler.runAsync(darkforest.plugin(), () -> apply(result, old, state == null ? null : GSON.fromJson(new String(state, StandardCharsets.UTF_8), JsonObject.class), files, everything, entry.name()));
                });
            } catch (IOException | RuntimeException e) {
                result.complete(new FamilyService.Result(false, "백업을 읽지 못했습니다: " + e.getMessage()));
            }
        });
        return result.orTimeout(60, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void apply(CompletableFuture<FamilyService.Result> result, FamilyData old, JsonObject state, Map<String, byte[]> files, boolean everything, String safety) {
        String members = "";
        if (everything) {
            FamilyService.Result restored = darkforest.familyService().restore(old);
            if (!restored.ok()) {
                result.complete(restored);
                return;
            }
            members = restored.message() + " ";
        }
        String done = members;
        Scheduler.runGlobal(darkforest.plugin(), () -> {
            try {
                String pylons = state == null || darkforest.pylonService() == null ? "파일런 정보가 없는 백업입니다." : darkforest.pylonService().restore(old.familyName(), state,
                        id -> files.get("pylon/storage/" + id + ".json"), everything);
                if (everything && darkforest.gameService() != null) darkforest.gameService().reinstate(old.familyName());
                result.complete(new FamilyService.Result(true, done + pylons + " 바꾸기 전 상태는 " + safety + " 에 있습니다."));
            } catch (RuntimeException e) {
                darkforest.plugin().getLogger().log(java.util.logging.Level.SEVERE, "가문을 되돌리다가 실패했습니다: " + old.familyName(), e);
                result.complete(new FamilyService.Result(false, "되돌리다가 실패했습니다: " + e.getMessage() + ". 바꾸기 전 상태는 " + safety + " 에 있습니다."));
            }
        });
    }
}
