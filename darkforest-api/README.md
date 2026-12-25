# darkforest-api

애드온이 컴파일 시 사용하는 공개 API입니다. `Darkforest`, `EnhanceApi`, `EnchantApi`, `CostRegistry` 인터페이스와 확장 계약, 값 record, 이벤트를 제공합니다. 구현은 `darkforest-core`에 있으며 서버에 설치한 Darkforest 플러그인이 제공합니다.

```kotlin
dependencies {
    compileOnly("io.github.snow1026:darkforest-api:<version>")
}
```

애드온의 `plugin.yml`에는 `depend: [Darkforest]`를 적고, API 클래스를 애드온 JAR에 포함하지 마세요. 예제와 이전 API에서 옮기는 방법은 저장소의 [README](../README.md#확장-api)를 참고하세요.
