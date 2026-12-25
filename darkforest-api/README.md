# darkforest-api

Darkforest 애드온이 컴파일할 때 사용하는 공개 API입니다. Paper, Spigot, Folia에서 같은 코드로 동작하며, 구현은 서버에 설치한 Darkforest 플러그인이 제공합니다.

```kotlin
dependencies {
    compileOnly("io.github.snow1026:darkforest-api:<버전>")
}
```

`plugin.yml`에는 `depend: [Darkforest]`를 적고, API 클래스를 애드온 JAR에 포함하지 마세요.

```java
Darkforest darkforest = Darkforest.get();
darkforest.items().give(player, ItemApi.ENHANCE_STONE, 3);
darkforest.enhance().open(player);
```

| 패키지 | 내용 |
|---|---|
| `io.github.lumpq.darkforest` | 진입점 `Darkforest` |
| `enhance`, `enchant`, `cost` | 강화, 랜덤 인챈트, 비용 종류 |
| `item`, `family`, `game`, `pylon` | 커스텀 아이템, 가문, 팀 게임, 파일런과 파일런 메뉴 버튼 |
| `avatar`, `end` | 접속 종료 아바타, 엔드 개방 |
| 각 패키지의 `event` | 다른 플러그인이 받을 수 있는 이벤트 |

모든 공개 타입에 한국어 Javadoc이 있습니다. 예제와 이전 API에서 옮기는 방법은 저장소의 [README](https://github.com/snow1026/Darkforest#확장-api)를 참고하세요.
