# Darkforest

야생 기반 팀 서바이벌 서버를 위한 **장비 강화 플러그인** (Paper). 모루를 열면 강화 창이 뜨고, 아이템을 1~10강까지 강화해
능력치와 10강 특수 능력을 얻습니다. 강화 가능 아이템, 확률, 비용, 능력치, 특수 능력, lore, GUI, 메시지까지 전부 yml 로 설정합니다.

## 빌드
- 요구 사항: JDK 25 (Paper 26.x 기준. 21 을 쓰면 `gradle.properties` 의 `javaVersion` 을 바꾸세요)
- `gradle.properties` 의 `paperApi` 를 사용 중인 Paper API 좌표로 맞춘 뒤 `./gradlew build` (또는 `gradle build`)
- 기존 프로젝트가 있다면 `src/main/java`, `src/main/resources` 만 덮어써도 됩니다.
- 결과물: `build/libs/Darkforest-<version>.jar` -> 서버 `plugins/`

## 설정 파일 (서버 `plugins/Darkforest/`)
| 파일 | 내용 |
|---|---|
| `config.yml` | 기본 설정: debug, 로그 기록, 효과/비용 종류 on/off (registry) |
| `force/force.yml` | 최대 강화, 확률, 표시 방식, lore, 강화 창(GUI), 미리보기, 사운드/파티클, 메시지, 월드 제한 |
| `force/items.yml` | 강화 가능 아이템 그룹 (패턴, exclude, 그룹별 최대 강화/확률) |
| `force/costs.yml` | 강화 비용, 환급, 커스텀 아이템(강화석 등), 보호 아이템 |
| `force/details/*.yml` | 능력치 7종 (공격속도, 공격피해, 채굴효율, 투사체 개수, 체력, 방어력, 이속) |
| `force/details/skills/*.yml` | 10강 특수 능력 14종 |

- 설정은 `/darkforest reload` 로 다시 읽습니다. (`stats.tick-interval` 만 재시작 필요)
- 서버의 설정 파일에 빠진 키는 jar 안의 기본값으로 대체됩니다. (파일은 수정하지 않음)
- 이미 만들어진 서버 파일은 업데이트로 덮어쓰지 않습니다. 새 기본값을 쓰려면 해당 파일을 지우고 다시 시작하세요.

## 명령어 / 권한
| 명령어 | 권한 | 설명 |
|---|---|---|
| `/darkforest open` | `darkforest.use` | 강화 창 열기 |
| `/darkforest reload` | `darkforest.admin` | 설정 다시 읽기 |
| `/darkforest give <플레이어> <id> [수량]` | `darkforest.admin` | costs.yml 의 커스텀 아이템 지급 |
| `/darkforest refresh` | `darkforest.admin` | 손에 든 아이템 lore 갱신 |
| `/darkforest setlevel <단계>` | `darkforest.admin` | 손에 든 아이템 강화 단계 설정 (테스트용) |
| `/darkforest info` | `darkforest.admin` | 손에 든 아이템의 적용 중인 능력치/특수 능력, 다음 강화 확률 |

## 기본 밸런스 (10강 기준)
| 장비 | 능력치 | 특수 능력 |
|---|---|---|
| 검 | 공격속도 +100% | 무적시간 무시, 흡혈 |
| 창 | 피해 +10 | 방패 파괴 |
| 도끼 | 피해 +10 | 방어력 5 무시 |
| 철퇴 | 피해 +50% | 30% 이상 피해 시 기절 |
| 활/쇠뇌 | 원거리 피해 +100% | 방패 삭제 |
| 삼지창 | 투사체 +10개 | 번개 일격 |
| 곡괭이/삽/괭이 | 채굴 속도 +100% | 광물 2배 / 자동 줍기 / 작물 2배 |
| 투구 | 방어력 +5 | 익사 면역 |
| 흉갑 | 체력 +10칸 | 가시 |
| 레깅스 | 체력 +10칸 | 화염/용암 면역 |
| 부츠 | 이속 +50% | 날기(이중 점프) |
| 겉날개 | 체력 +10칸 | 낙하/벽 충돌 면역 |
| 말/앵무조개 갑옷 | 방어력 +10 | 받는 피해 25% 감소 |

모든 장비에 파괴 불가. 확률은 전 단계 100% 성공, 비용 없음이 기본값입니다.

## 확장 API (외부 플러그인)
`plugin.yml` 에 `depend: [Darkforest]` 후 `ForceApi` 사용.

```java
// 새 특수 능력: ForceSkill 상속 (+ Listener)
ForceApi.registerSkill(new MySkill(this));         // 설정: plugins/Darkforest/force/details/skills/<id>.yml (jar 의 같은 경로 파일이 자동 복사)
ForceApi.registerStat(new AttributeStat(this, "luck", "luck", AttributeStat.Mode.FLAT));
ForceApi.registerCostType(new MyCostType(this));   // costs.yml 에서 type: <id>
ForceApi.registerLorePlaceholder(this, "owner", ctx -> "...");
ForceApi.registerLoreSection(this, "set-bonus", (rule, level, item) -> List.of(...));
```
- 이벤트: `ForceEnhanceEvent`(강화 직전, 취소/확률 변경 가능), `ForceEnhancedEvent`(결과 처리 후)
- 편의 메서드: `ForceApi.getLevel / setLevel / isEnhanceable / maxLevel / refreshLore`
- 효과 설정 yml 의 `lore:` / 항목의 단순 값은 lore 치환자로 자동 노출됩니다. (`<ticks>`, `<math:'duration_ticks/20':1>` 등)

## 패키지 구조
```
io.github.lumpq.darkforest
 ├─ Darkforest                메인
 └─ force
     ├─ Force / ForceConfig / ForceGui / ForceCommand
     ├─ api      ForceEffect·ForceStat·ForceSkill·AttributeStat·ForceApi·Binding·Curve ... + api.event
     ├─ engine   StatTicker(틱 검사), ProjectileTagListener, JoinListener
     ├─ stat     DamageStat, ProjectileCountStat
     ├─ skill    특수 능력 13개 클래스 (14종)
     ├─ lore     LoreSpec·LoreParser(<value>, <math>)·LoreRenderer·PreviewRenderer
     └─ cost     비용 종류 6종 + CustomItems(강화석) + 보호 아이템
```
