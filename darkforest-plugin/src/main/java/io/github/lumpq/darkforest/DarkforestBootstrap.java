package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.integration.DarkforestApiProvider;
import org.bukkit.plugin.ServicePriority;

/**
 * plugin.yml 의 main 클래스. core 의 {@link Darkforest} 를 그대로 쓰고,
 * 통합 JAR 에서만 존재하는 {@link DarkforestApiProvider} 를 서비스로 등록하는 부분만 맡습니다.
 * (등록 여부는 core 의 시작 보고서 "확장 API 서비스" 항목에 표시됩니다.)
 */
public final class DarkforestBootstrap extends Darkforest {
    @Override
    protected boolean registerApiService() {
        getServer().getServicesManager().register(DarkforestApi.class, new DarkforestApiProvider(), this, ServicePriority.Normal);
        return true;
    }
}
