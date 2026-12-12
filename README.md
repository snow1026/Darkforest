# Darkforest

Paper 서버용 장비 강화·엔드/네더 규칙·리소스팩 플러그인입니다. 강화 가능 아이템, 그룹별 최대 단계와 확률, 재료/보호석, 능력치·특수 능력, lore, GUI, 메시지, 엔드 일정, 드래곤 설정, 리소스팩 제작과 배포를 YAML로 조정할 수 있습니다.

## 목차
- [요구 사항 및 설치](#요구-사항-및-설치)
- [설정 파일 전체 목록](#설정-파일-전체-목록)
- [운영자 설정 가이드](#운영자-설정-가이드)
- [명령어와 권한](#명령어와-권한)
- [확장 API](#확장-api)
- [코드 구성](#코드-구성)
- [개발 및 검증](#개발-및-검증)

## 요구 사항 및 설치
- 서버: Paper 26.3 계열 (플러그인 `api-version`은 `26.3`으로 선언되어 있습니다).
- 빌드 JDK: Java 25.
- Vault 경제 비용을 사용할 때는 Vault와 호환 경제 플러그인이 필요합니다. Vault가 없어도 다른 비용 시스템은 사용할 수 있습니다.
- 빌드: 저장소 루트에서 `gradle build` 실행. Gradle Wrapper 스크립트가 프로젝트에 포함된 경우 `gradlew.bat build`도 사용할 수 있습니다.
- 산출물: `build/libs/Darkforest-<version>.jar`를 서버의 `plugins/`에 넣고 서버를 재시작합니다.

플러그인이 처음 실행되면 기본 설정을 `plugins/Darkforest/`에 생성합니다. 기존 설정을 백업한 뒤 원하는 파일을 수정하고 `/darkforest reload`를 실행하세요. `plugin.yml`은 명령어·권한과 플러그인 메타데이터이므로 서버에서 설정하는 파일이 아니라 개발/빌드용 리소스입니다.

## 설정 파일 전체 목록

설정 파일은 주석을 포함한 기본 예제로 제공됩니다. 주석(`#`)은 설명일 뿐 YAML 값으로 읽히지 않으므로 필요한 값만 수정하고 주석은 자유롭게 유지하거나 보강할 수 있습니다.

| 서버 파일 | 조정 대상 |
|---|---|
| `config.yml` | 강화 시스템 전체 on/off, 디버그 및 강화 로그, 효과/비용 등록 on/off, 엔드 일정·접속·드래곤·엔드시티, 네더 화염, 워든 드롭, 엔드 메시지 |
| `force/force.yml` | 기본 최대 강화와 확률, 능력치 갱신 주기, 월드 제한, 10강 연출, 아이템 표시/lore, 강화 미리보기, GUI, 소리·파티클·강화 결과 메시지 |
| `force/items.yml` | 어떤 재료를 강화할지, 그룹 분류, 제외 패턴, 그룹별 최대 단계와 확률 재정의 |
| `force/costs.yml` | 단계·그룹별 비용, 비용 결과 환급, 커스텀 재료, 보호 아이템과 보호 단계 |
| `force/details/attack-speed.yml` | 공격 속도 증가 |
| `force/details/damage-boost.yml` | 근접 및 원거리 공격 피해 증가 |
| `force/details/mining-efficiency.yml` | 채굴 속도 증가 |
| `force/details/projectile-count.yml` | 활·쇠뇌·삼지창의 추가 투사체 |
| `force/details/max-health.yml` | 최대 체력 증가 |
| `force/details/armor.yml` | 방어력 증가 |
| `force/details/move-speed.yml` | 이동 속도 증가 |
| `force/details/skills/*.yml` | 무적시간 무시, 방패 삭제/파괴, 방어력 무시, 기절, 광물/작물 추가 드롭, 자동 줍기, 번개, 피해 면역/감소, 가시, 이중 점프, 파괴 불가, 흡혈 등 14개 특수 능력 |
| `pack.yml` | 리소스팩 생성 형식, 원본 에셋 변환, zip 출력, 플레이어 전송 및 내장 호스팅 |
| `plugin.yml` | 개발자가 관리하는 Paper 메타데이터, 명령어, 별칭, 기본 권한 (서버 설정용이 아님) |

플러그인 데이터 폴더의 `data.yml`, `force/enhance-log.txt`, `pack/build/`, `pack/registry.yml`은 실행 중 생성·갱신되는 데이터입니다. `data.yml`에는 드래곤 처치에 따른 엔드 폐쇄 상태가 저장됩니다. `pack/registry.yml`은 글리프 코드포인트 배정 기록이므로 직접 삭제하지 않는 것을 권장합니다.

### 설정 반영과 기본값
- `/darkforest reload` 또는 `/darkforest reload all`: 공통 설정과 강화·리소스팩·엔드 설정을 모두 다시 읽습니다.
- `/darkforest reload force`: 강화 설정, 아이템 그룹, 효과, 비용을 다시 읽습니다.
- `/darkforest reload pack`: 리소스팩 설정을 다시 읽습니다.
- `/darkforest reload end`: 공통 설정과 엔드/네더 동작을 다시 읽고 관련 반복 작업을 재시작합니다.
- `stats.tick-interval`은 능력치 검사 작업의 주기이므로 변경 후 서버 재시작이 필요합니다. `plugin.yml`의 명령어/권한 변경도 플러그인 재빌드와 서버 재시작이 필요합니다.
- 서버 파일에서 키를 생략하면 JAR의 기본값을 사용하지만, 기본값이 서버 파일에 자동으로 써지지는 않습니다. 이미 생성된 설정은 업데이트 시 덮어쓰지 않으므로 새 기본 예제가 필요하면 먼저 백업한 뒤 해당 파일을 제거하고 재시작하세요.

### YAML 작성 규칙
- 들여쓰기는 공백을 사용하고 같은 계층의 들여쓰기 폭을 일관되게 유지합니다. 탭 문자로 들여쓰지 마세요.
- 시간은 `1d2h30m10s` 형식이며, 숫자만 쓰면 초입니다. 시각과 날짜는 YAML이 숫자로 오해하지 않도록 따옴표로 감싸세요. 예: `"19:00:00"`, `"2026-12-25 20:00:00"`.
- 플레이어에게 표시되는 대부분의 문구는 MiniMessage를 사용합니다. 예: `"<gold>강화 성공</gold>"`; 꺾쇠 괄호를 일반 문자로 표시하려면 MiniMessage escaping 규칙을 따르세요.
- 아이템 재료명은 Bukkit `Material` 이름(예: `DIAMOND_SWORD`), 그룹명은 `force/items.yml`의 키를 사용합니다. 그룹 키를 상세 효과/비용 YAML에서 잘못 쓰면 효과가 적용되지 않거나 로그 경고가 발생할 수 있습니다.
- 숫자 확률은 퍼센트 단위로 적고, 효과별 `levels`를 지정하면 `total` 기반 직선 증가보다 단계별 값이 우선합니다.

## 운영자 설정 가이드

### 강화 대상·단계·확률
`force/items.yml`의 그룹 키(예: `sword`)는 다른 효과 YAML의 `targets`와 `costs.yml`의 `groups`에서 공통으로 참조합니다. `match`는 재료명 패턴이며 `*`는 임의 문자열, `exclude`는 그룹에서 제외할 패턴입니다. 예를 들어 `"*_SWORD"`는 모든 검, `"WOODEN_*"`은 나무 도구입니다. 특정 그룹에서만 최대 단계를 바꾸거나 확률을 다르게 하려면 해당 그룹에 `max-level`과 `chances`를 지정합니다.

`force/force.yml`의 `chances` 키는 시도 후 도달할 목표 강화 단계입니다. `"7"`은 6강에서 7강으로 시도하는 확률이며 `"1-5"`처럼 구간을 쓸 수 있습니다.

| `chance-mode` | 의미 |
|---|---|
| `on-fail` | `success`는 전체 시도의 성공률입니다. 실패한 시도 중 `destroy` 비율로 파괴되고, 파괴되지 않은 나머지 실패 중 `down` 비율로 하락하며 나머지는 단계가 유지됩니다. |
| `absolute` | `success`, `down`, `destroy`는 모두 전체 시도 중 각각의 확률이며, 남는 확률은 단계 유지 실패입니다. |

그룹별 확률 값은 기본 `force.yml` 확률을 덮어씁니다. 확률 합계가 의도와 다르게 보이지 않도록 `/force info`와 GUI 미리보기로 실제 적용 값을 확인하세요.

### 능력치와 특수 능력
효과 YAML의 `targets` 아래에서 `items.yml` 그룹에 효과를 지정합니다. 공통 필드는 다음과 같습니다.

| 키 | 설명 |
|---|---|
| `groups` | 지정한 상세 키 대신 한 항목을 여러 그룹에 적용합니다. `groups: [bow, crossbow]` 형태이며 `"*"`는 전체 그룹입니다. |
| `enabled` | 해당 대상 설정만 끕니다. 기본값은 `true`. |
| `level` | 발동/해금 단계. `max`는 해당 아이템의 최대 강화 단계, 숫자는 고정 단계입니다. 생략된 능력치는 기본 1강, 특수 능력은 기본 최대 강화에서 발동합니다. |
| `from-level`, `to-level` | 능력치 증가 구간의 시작/도달 단계입니다. `to-level` 생략 시 아이템의 최대 단계까지 선형 증가합니다. |
| `total` | `to-level`에서의 누적 증가량입니다. 단계별로 선형 증가합니다. |
| `levels` | 특정 단계/구간의 누적량을 직접 지정하며, 지정하면 `total` 대신 사용합니다. 예: `levels: { "1-5": 10, "6-9": 25, "10": 100 }`. |
| `slots` | 적용 장착 칸을 지정합니다. 예: `[HAND, OFF_HAND, HEAD, CHEST, LEGS, FEET, BODY]`. 생략하면 재료의 기본 장착 위치에 적용됩니다. |
| `lore` | 해당 효과 또는 대상 그룹에만 표시 이름·단위·숫자 형식·줄 설명을 덮어씁니다. |

능력치의 `mode`는 `percent`(기본 attribute 값에 비례해 증가) 또는 `flat`(수치를 그대로 더함)입니다. 특수 효과별 추가 키와 적용 방식을 포함한 예제는 각각의 `force/details/*.yml` 및 `force/details/skills/*.yml` 주석을 참고하세요. `config.yml`의 `registry.stats`, `registry.skills`에서 ID별로 효과를 끌 수 있습니다.

기본 설정의 최대 단계 기준 효과 예시는 아래와 같습니다. 실제 값과 그룹 연결은 모두 각 상세 YAML에서 변경할 수 있습니다.

| 장비 그룹 | 능력치 예시 | 특수 능력 예시 |
|---|---|---|
| 검 | 공격 속도 +100% | 무적시간 무시, 흡혈 |
| 창 | 공격 피해 +10 | 방패 파괴 |
| 도끼 | 공격 피해 +10 | 방어력 무시 |
| 철퇴 | 공격 피해 +50% | 높은 단일 피해 시 기절 |
| 활/쇠뇌 | 원거리 피해 +100% | 방패 삭제 |
| 삼지창 | 추가 투사체 10개 | 번개 일격 |
| 곡괭이/삽/괭이 | 채굴 효율 +100% | 광물/작물 추가 드롭, 자동 줍기 |
| 투구 | 방어력 +5 | 익사 피해 면역 |
| 흉갑 | 최대 체력 +20 (하트 10칸) | 가시 |
| 레깅스 | 최대 체력 +20 (하트 10칸) | 화염/용암 피해 면역 |
| 부츠 | 이동 속도 +50% | 이중 점프 |
| 겉날개 | 최대 체력 +20 (하트 10칸) | 낙하/벽 충돌 피해 면역 |
| 말/앵무조개 갑옷 | 방어력 +10 | 받는 피해 25% 감소 |

### 비용·커스텀 아이템·보호석
`force/costs.yml`의 내장 비용 타입은 `item`, `exp-level`, `exp-points`, `food`, `health`, `money`입니다. `money`는 Vault 경제 연동이 있어야 실제 사용할 수 있습니다. `items:` 아래 커스텀 아이템을 정의한 뒤 비용이나 보호석에서 해당 ID를 참조하고, `/force give <플레이어> <id> [수량]`으로 지급할 수 있습니다.

비용 단계 키는 목표 강화 단계이며, 항목이 없으면 비용이 없습니다. `default`에 전역 비용을 넣고 `groups` 아래 그룹별 비용으로 덮어쓸 수 있습니다. `refund`는 결과별 환급률(0~100%)입니다. `protections`는 파괴/하락 결과 때 보호 아이템을 소모해 결과를 단계 유지 실패로 바꿉니다. 해당 기능의 재료 비교 기준(`match`), 적용 단계(`levels`), 그룹(`groups`)을 주석과 함께 조정하세요.

### 아이템 lore와 GUI
`force/force.yml`의 `display`는 강화 단계 표기를 별 또는 숫자로 정하고, `lore.layout`은 아이템 lore에 붙는 블록의 순서를 정합니다. `lore.stats.mode`는 `custom`(사용자 템플릿) 또는 `minecraft`(바닐라 속성 툴팁 형태)입니다. `minecraft` 모드는 실제 능력치가 없는 투사체 수 같은 값도 `extra-lines`로 보일 수 있습니다. `lore.enabled: false`이면 단계 표기만 남기고 능력치/특수 능력 lore를 끕니다.

효과 줄 템플릿에서 자주 쓰는 값은 `<name>`, `<value>`, `<unit>`, `<level>`, `<max>`, `<req>`, `<group>`, `<id>`입니다. 그룹별 추가 단순 설정값도 `<ticks>`처럼 사용할 수 있습니다. 숫자 서식은 `<value:1:sign>`(소수 1자리, 양수에 `+`) 및 `<value:int>` 등을, 계산식은 `<math:'duration_ticks/20':1>` 형태를 사용합니다. 계산식은 `+ - * / % ( )`, `min`, `max`, `pow`, `floor`, `ceil`, `round`, `abs`를 지원합니다.

GUI의 `rows`는 1~6, `target-slot`과 각 GUI 아이템 `slot`은 0부터 시작하는 슬롯 번호입니다. `filler`, `target-empty`, `info`, `anvil`, `decorations`의 재료·이름·lore·툴팁을 바꿀 수 있습니다. 배경 GUI는 `pack/ui/force/<이름>.png` 에셋과 리소스팩이 필요합니다.

### 엔드·네더·리소스팩
- `config.yml`의 엔드 스케줄은 `FIXED`, `DAILY`, `WEEKLY`, `MONTHLY`를 지원합니다. 하나라도 현재 열려 있는 스케줄이 있으면 엔드가 열립니다. `end-access.enabled: false` 또는 유효 스케줄이 없으면 일정 제한 없이 열립니다. 단, 드래곤 처치로 저장된 폐쇄 상태는 별도이며 `/end reopen`으로 해제해야 합니다. 시간대는 `timezone`으로 지정합니다.
- `config.yml`의 `dragon`에서 체력, 근접 공격 피해, 브레스, 번개·졸개·포효·운석 스킬을 조정하고, `end-close`에서 드래곤 처치 후 엔드 폐쇄 시점을 설정합니다. `end-city`, `nether-fire`, `warden-drop`도 같은 파일에서 관리합니다.
- 리소스팩 원본은 `plugins/Darkforest/pack/`에 둡니다. 경로 첫 폴더가 `pack.yml`의 `types` 키와 연결됩니다. 예: `pack/ui/force/classic.png` → `type: ui`, `path: force/classic`.
- `/darkforest pack sample`로 예제 에셋을 만들고, `/darkforest pack build`로 zip을 생성합니다. 플레이어에게 보내려면 외부 URL을 설정하거나 `pack.yml`의 내장 `host`를 켜고, `send.enabled`로 자동 전송을 설정합니다. 방화벽/포트포워딩과 공개 URL 설정에 유의하세요.

## 명령어와 권한

| 명령어 | 권한 | 설명 |
|---|---|---|
| `/force open` | `darkforest.use` | 플레이어가 강화 GUI를 엽니다. |
| `/force give <플레이어> <id> [수량]` | `darkforest.admin` | `costs.yml`의 커스텀 아이템을 지급합니다. |
| `/force refresh` | `darkforest.admin` | 손에 든 아이템의 lore를 현재 설정으로 갱신합니다. |
| `/force setlevel <단계>` | `darkforest.admin` | 손에 든 강화 가능 아이템의 단계 설정 (관리/테스트용). |
| `/force info` | `darkforest.admin` | 손에 든 아이템의 그룹, 단계, 효과, 다음 확률을 확인합니다. |
| `/end` 또는 `/end status` | 없음 | 엔드 상태, 다음 개방 시각, 폐쇄 예정 시간을 확인합니다. |
| `/end reopen` | `darkforest.admin` 또는 `enderedit.admin` | 드래곤 처치로 저장된 엔드 폐쇄 상태를 해제합니다. |
| `/darkforest reload [all\|force\|pack\|end]` | `darkforest.admin` | 설정을 다시 읽습니다. 인수 생략 시 `all`. |
| `/darkforest pack <build\|info\|glyphs\|sample\|send> [플레이어]` | `darkforest.admin` | 리소스팩 생성·정보·글리프 확인·예제 생성·전송. |

`/darkforest force ...`도 `/force ...`와 동일하게 동작하고 `/darkforest end ...`도 사용할 수 있습니다. `/ender`, `/enderedit`, `/ee`는 `/end` 별칭입니다. 명령어와 인수는 탭 완성을 지원합니다. 기본 권한은 `darkforest.admin`과 `enderedit.admin`이 OP, `darkforest.use`는 전체 사용자, `enderedit.bypass`는 OP입니다.

## 확장 API

API 패키지는 `io.github.lumpq.darkforest.force.api`입니다. 애드온 `plugin.yml`에 `depend: [Darkforest]`를 선언해 Darkforest가 먼저 로드되게 하고, 애드온 빌드에서는 Darkforest API를 compile-only 의존성으로 사용하세요(서버에 플러그인 JAR는 각각 별도로 설치하며 API를 애드온에 shade하지 마세요).

### 공개 API 요약
- 아이템 조회/수정: `ForceApi.isEnhanceable(item)`, `getLevel(item)`, `setLevel(item, level)`, `maxLevel(item)`, `refreshLore(item)`.
- 효과 등록/조회: `registerStat`, `registerSkill`, `stat(id)`, `skill(id)`, `stats()`, `skills()`. ID는 전역으로 고유해야 합니다.
- 비용 확장: `registerCostType` / `unregisterCostType`, `costType(id)`, `costTypes()`, `costEnabled(type)`.
- lore 확장: `registerLorePlaceholder(owner, name, function)` 및 `registerLoreSection(owner, name, section)`.
- 장착/투사체 정보: `equipped(entity)`, `naturalSlot(material)`, `launchInfo(projectile)`, `handleLaunch(...)` 등.
- 설정 갱신: `reloadAll()`. 외부 플러그인이 종료되면 해당 플러그인이 등록한 효과·비용·lore 요소는 자동 정리됩니다.
- 이벤트: `ForceEnhanceEvent`는 비용 차감 전 발생하며 취소, 취소 메시지 설정, 이번 시도의 확률 변경이 가능합니다. `ForceEnhancedEvent`는 결과 처리 후 발생하는 읽기 전용 알림이며 퀘스트/통계/보상 연동에 적합합니다. 파괴 결과에도 파괴 전 아이템 복사본이 포함됩니다.

### 바닐라 속성 능력치 등록 예시

```java
package example.addon;

import io.github.lumpq.darkforest.force.api.AttributeStat;
import io.github.lumpq.darkforest.force.api.ForceApi;
import net.kyori.adventure.text.Component;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class ExampleAddon extends JavaPlugin {
    @Override
    public void onEnable() {
        ForceApi.registerStat(new AttributeStat(
                this, "addon-damage", "attack_damage", AttributeStat.Mode.FLAT));

        ForceApi.registerLorePlaceholder(this, "addon-name", context -> "추가 효과");
        ForceApi.registerLoreSection(this, "addon-note", (rule, level, item) ->
                List.of(Component.text("세트 효과 안내")));
    }
}
```

`AttributeStat`은 공격력·이동 속도 같은 Bukkit `Attribute`를 추가하는 간단한 방법입니다. 애드온 JAR의 `src/main/resources/force/details/addon-damage.yml`에 상세 설정을 포함하면 최초 등록 시 Darkforest 데이터 폴더의 같은 경로로 복사됩니다. 예:

```yaml
lore:
  name: "추가 공격력"
  unit: ""
targets:
  sword:
    mode: flat
    total: 3
```

외부 효과는 `config.yml`의 `registry.auto-enable-external`(기본 `true`) 또는 `registry.stats.addon-damage` 값으로 활성화 여부를 조정할 수 있습니다. lore 섹션을 화면에 넣으려면 `force/force.yml`의 `lore.layout` 목록에 `addon-note`를 추가합니다. 등록 플러그인이 비활성화되면 해당 등록은 자동 해제됩니다.

### 사용자 정의 일반 능력치

바닐라 `Attribute`로 표현할 수 없는 효과는 `ForceStat`을 상속해 구현합니다. `bucket(binding)`이 null이 아닌 값이면 장착 중인 아이템들의 `Active.value()`를 버킷별로 합산해 `apply(entity, totals)`에 전달합니다. 이벤트 기반 능력치는 `bucket`에서 null을 반환하고 이벤트 핸들러에서 `activeOn(entity)`로 활성 효과를 조회하면 됩니다. 클래스가 Bukkit `Listener`를 구현하면 `registerStat`이 리스너 등록도 처리합니다.

```java
package example.addon;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.Binding;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceStat;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExampleAddon extends JavaPlugin {
    @Override
    public void onEnable() {
        ForceApi.registerStat(new DamageReductionStat(this));
    }

    public static final class DamageReductionStat extends ForceStat implements Listener {
        public DamageReductionStat(JavaPlugin owner) {
            super(owner, "addon-damage-reduction");
        }

        @Override
        public String bucket(Binding binding) {
            return null; // 이벤트에서 직접 처리하므로 틱 합산 대상이 아님
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamage(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof LivingEntity entity)) return;
            double percent = 0;
            for (Active active : activeOn(entity)) percent += active.value();
            if (percent > 0) {
                event.setDamage(event.getDamage() * Math.max(0, 1 - percent / 100.0));
            }
        }
    }
}
```

이 능력치의 설정은 애드온 JAR의 `src/main/resources/force/details/addon-damage-reduction.yml`에 둡니다. 여기서는 흉갑 그룹에서 최대 강화 시 피해를 15% 줄이는 예입니다.

```yaml
lore:
  name: "피해 감소"
  unit: "%"
targets:
  chestplate:
    level: max
    total: 15
```

직접 구현한 능력치도 기본 능력치와 똑같이 `config.yml`의 `registry.stats.addon-damage-reduction`으로 켜고 끌 수 있으며, `force/force.yml`의 능력치 로어 순서·표시 설정을 따릅니다. 단계별 값은 `targets`의 `total` 또는 `levels`로 설정하고, `Active`에서 단계별 계산값과 `Binding` 설정을 읽을 수 있습니다. 애드온이 비활성화되면 등록한 핸들러와 효과는 자동 해제됩니다.

### 사용자 정의 특수 능력

특수 능력은 `ForceSkill`을 상속하며 필요하면 Bukkit `Listener`를 함께 구현합니다. `ForceApi.registerSkill`은 객체가 `Listener`일 때 이벤트 리스너도 등록합니다. `mainHand(entity)`로 주 손의 활성 효과를 확인할 수 있고, 투사체 기반 효과는 `projectile(projectile)`로 발사 시점에 기록된 강화 정보를 조회합니다.

```java
import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.Plugin;

public final class ExampleSkill extends ForceSkill implements Listener {
    public ExampleSkill(Plugin owner) {
        super(owner, "addon-example");
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Active active = mainHand(event.getPlayer());
        if (active == null) return;
        // 여기에서 active.value(), active.settings(...) 등을 이용해 효과를 처리합니다.
    }
}
```

이 클래스는 애드온의 `onEnable()`에서 `ForceApi.registerSkill(new ExampleSkill(this))`로 등록하고, `src/main/resources/force/details/skills/addon-example.yml`에 대상 그룹/해금 단계/설정값을 둡니다. `ForceEffect`를 직접 상속하기보다 `ForceStat` 또는 `ForceSkill`을 사용하세요. 효과별 `targets.<그룹>`의 숫자·문자열·불리언 값은 `Active`의 `binding().params()`와 lore 치환자에서 접근할 수 있으며, `parseSettings`를 구현하면 사용자 정의 설정 객체를 `Active.settings(...)`로 전달할 수 있습니다.

### 비용 타입과 이벤트
- 사용자 비용 타입은 `ForceCostType`을 구현해 `id()`, `owner()`, `parse(ConfigurationSection, CustomItems)`를 제공하고 `ForceApi.registerCostType(...)`로 등록합니다. 반환하는 `CostEntry`는 표시명/수량, 보유 확인(`has`), 차감(`take`), 보유량 표시(`haveText`), 선택적 환급(`refund`)을 구현합니다. YAML에서는 `type: <등록한 id>`를 사용합니다.
- 강화 시도 전에는 `ForceEnhanceEvent`에서 `getPlayer()`, `getItem()`, `getRule()`, `getLevel()`, `getTarget()`, `getChance()`를 읽고 `setCancelled(...)`, `setCancelMessage(...)`, `setChance(...)`를 사용할 수 있습니다. 아이템은 복사본으로 제공됩니다.
- 강화 직후 `ForceEnhancedEvent`는 `getFromLevel()`, `getToLevel()`, `getResult()`, `isProtectedUsed()`를 제공합니다. 결과 종류는 `Force.Result`의 `SUCCESS`, `FAIL`, `DOWN`, `DESTROY`입니다.

## 코드 구성

| 소스 경로 | 책임 |
|---|---|
| `src/main/java/io/github/lumpq/darkforest/Darkforest.java` | 플러그인 시작/종료, 내장 효과 등록, 리스너·반복 작업·명령어 초기화 |
| `command/` | `/darkforest` 라우팅, 리로드 및 탭 완성 |
| `force/Force.java`, `ForceConfig.java` | 강화 설정 로드, 단계/PDC, 확률 판정, 메시지·효과·로어 갱신 |
| `force/ForceGui.java`, `ForceCommand.java` | 강화 GUI 이벤트와 `/force` 하위 명령 |
| `force/api/` 및 `force/api/event/` | 애드온 확장 인터페이스, 효과 모델, API 및 강화 이벤트 |
| `force/cost/` | 비용 타입 구현, 비용 검사/차감/환급, 커스텀 아이템과 보호석 |
| `force/engine/` | 장비 능력치 주기 처리, 접속 시 처리, 투사체 강화 정보 기록 |
| `force/stat/`, `force/skill/` | 내장 능력치 7종과 특수 능력 구현 |
| `force/lore/` | MiniMessage lore 템플릿, 숫자/수식 파싱, 바닐라 속성 툴팁 및 GUI 미리보기 |
| `game/ender/` | 엔드 일정·출입·드래곤 처치/부활/스킬·관리 명령 |
| `game/nether/` | 시간 문자열 파싱과 네더 화염 규칙 |
| `pack/` | 이미지·아이템·사운드 에셋 변환, 글리프 관리, zip 생성·호스팅·전송 |
| `src/main/resources/` | 사용자 기본 YAML, `plugin.yml`, 효과별 예제 설정 |
| `src/test/` | JUnit 테스트 |

## 개발 및 검증
- Java toolchain은 `build.gradle.kts`에서 25로 지정됩니다. Paper API 26.3을 compile-only로 사용합니다.
- 테스트는 JUnit 5이며 `gradle test`로 실행합니다. 패키징은 `gradle build`입니다.
- 변경 후 YAML 들여쓰기와 재료/그룹 ID를 확인하고 서버 로그에서 설정 파싱 경고를 확인하세요. 운영 서버 설정을 바꾸기 전에 백업하고, 게임 내 `/force info`, `/end status`, `/darkforest pack info`로 반영 여부를 확인하세요.
