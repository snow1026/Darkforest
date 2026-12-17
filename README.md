# Darkforest

Spigot·Paper·Folia 서버용 장비 강화·랜덤 인챈트·엔드/네더 규칙·리소스팩·디스코드 인증·접속 종료 아바타 플러그인입니다. 강화·인챈트 확률과 비용, 능력치·특수 능력, GUI와 메시지, 엔드 일정과 드래곤, 리소스팩을 YAML로 조정할 수 있으며 애드온용 API도 제공합니다.

## 목차
- [요구 사항 및 설치](#요구-사항-및-설치)
- [디스코드 인증](#디스코드-인증)
- [접속 종료 아바타](#접속-종료-아바타)
- [설정 파일 전체 목록](#설정-파일-전체-목록)
- [운영자 설정 가이드](#운영자-설정-가이드)
- [랜덤 인챈트 시스템](#랜덤-인챈트-시스템)
- [명령어와 권한](#명령어와-권한)
- [확장 API](#확장-api)
- [모듈 및 플랫폼 설계](#모듈-및-플랫폼-설계)
- [코드 구성](#코드-구성)
- [개발 및 검증](#개발-및-검증)

## 요구 사항 및 설치

- Paper 산출물: 1.21.11, 26.1.1, 26.1.2, 26.2, 26.3, 26.4. 별도 Spigot/Folia 산출물은 1.21.11 API 대상으로 빌드합니다. 실제 서버별 smoke test는 아직 수행하지 않았습니다.
- Java: 빌드 및 서버 실행에 Java 25가 필요합니다.
- 빌드: 저장소 루트에서 `.\gradlew.bat build`를 실행하면 기본 JAR과 플랫폼별 JAR이 생성됩니다.
- 설치: 서버 플랫폼/버전과 일치하는 JAR을 `darkforest-plugin/build/libs/`에서 골라 `plugins/`에 복사하고 서버를 재시작합니다. 분류자가 없는 기본 JAR은 Paper 26.4용입니다.
- 선택 연동: Vault와 호환 경제 플러그인은 강화/인챈트에서 `money` 비용을 쓸 때 필요합니다. 한글 `userName` 이름표 패킷 변환은 Paper 버전별 JAR에서만 제공됩니다.
- 첫 실행: Paper는 `plugin.yml`의 `libraries`에 선언된 JDA 6.7.0을 내려받고, Spigot/Folia JAR은 필요한 JDA/Adventure 구성요소를 포함합니다.

플러그인이 처음 실행되면 기본 설정을 `plugins/Darkforest/`에 생성합니다. 운영 서버의 설정과 데이터 폴더를 백업한 뒤 파일을 수정하고 해당 reload 명령을 실행하세요. 설정 파일은 업데이트 시 기존 파일을 덮어쓰지 않으므로 새 옵션이 자동으로 추가되지 않을 수 있습니다. `plugin.yml`은 명령어·권한·라이브러리 등 빌드에 포함되는 메타데이터이며 서버 설정 파일이 아닙니다.

> **처음 설치할 때:** `config.yml`의 `auth.enabled` 기본값은 `true`입니다. 인증을 사용할 계획이라면 Discord 봇을 설정하거나 게임/콘솔에서 관리 등록을 먼저 하세요. 인증 없이 운영하려면 `auth.enabled: false`로 변경한 뒤 설정을 다시 읽습니다.

## 디스코드 인증

디스코드에 등록된 플레이어만 접속을 허용할 수 있습니다. 인증은 `config.yml`의 `auth.enabled`로 켜고 끄며 기본값은 `true`입니다. `bypass-ops: true`이면 OP는 미등록 상태로도 접속할 수 있습니다.

### Discord 봇 준비

1. [Discord Developer Portal](https://discord.com/developers/applications)에서 애플리케이션과 봇을 만들고 토큰을 발급합니다.
2. OAuth 초대 링크에 `bot` 및 `applications.commands` scope를 포함하고 봇을 대상 서버에 초대합니다.
3. 봇에 채널 보기·메시지 보내기 권한을 부여합니다. 닉네임 변경이나 역할 지급을 쓸 경우 `Manage Nicknames` 및 `Manage Roles` 권한도 부여합니다.
4. 봇 역할을 변경 대상 멤버와 지급할 역할보다 위로 이동합니다. 서버 소유자의 닉네임은 봇이 바꿀 수 없습니다.
5. 개발자 모드에서 서버 ID를 복사하고 `config.yml`의 `auth.discord.token`, `guild-id`를 설정합니다. 토큰은 비밀번호처럼 취급하고 공개 저장소나 로그에 올리지 마세요.
6. 기본 `commands.prefix: "/"`는 Discord 슬래시 명령어를 사용합니다. `!` 등 다른 접두사를 쓰면 Bot 설정의 **Message Content Intent**도 활성화해야 합니다.
7. `/darkforest reload auth`를 실행하거나 서버를 재시작합니다. Paper는 JDA 6.7.0을 `libraries` 설정으로 내려받으므로 서버의 인터넷 연결이 필요합니다.

`command-channel-id`를 지정하면 해당 채널에서만 일반 사용자의 등록 명령을 허용합니다. `register-role-ids`가 비어 있지 않으면 그 역할이 있는 멤버만 등록할 수 있습니다. `admin-role-ids`에 지정한 역할 또는 Discord `ADMINISTRATOR` 권한이 있으면 관리 명령을 사용할 수 있으며, 관리자는 채널·등록 역할·계정당 등록 수 제한의 영향을 받지 않습니다. `registered-role-id`는 등록 성공 시 지급할 선택 역할입니다.

### Discord 명령어

기본 접두사 `/`를 사용할 때의 기본 명령입니다. 이름은 `config.yml`의 `auth.commands`에서 바꿀 수 있습니다.

| 기본 명령어 | 권한 | 설명 |
|---|---|---|
| `/등록 <minecraftName> <userName>` | 등록 정책에 따름 | 본인의 Discord 계정으로 게임 계정과 표시 이름을 등록합니다. |
| `/등록삭제 <userName>` | 관리자 | 등록을 삭제하고, 접속 중이면 추방합니다. 가능한 경우 Discord 닉네임과 역할도 복구합니다. |
| `/등록차단 <userName>` | 관리자 | 등록을 삭제하고 해당 게임 계정·Discord 계정·이름의 재등록을 차단합니다. |
| `/차단해제 <userName>` | 관리자 | 등록 차단을 해제합니다. |
| `/등록정지`, `/등록시작` | 관리자 | 등록 전체를 중지하거나 다시 허용합니다. 정지 상태는 저장되어 재시작 후에도 유지됩니다. |

### 게임 및 콘솔 관리 명령어

관리 명령은 `/darkforest auth <하위 명령>` 또는 루트 별칭 `/df auth <하위 명령>`으로 실행합니다. 콘솔에서는 앞의 `/`를 생략할 수 있습니다. `/auth`나 `/인증` 단독 명령은 등록되어 있지 않습니다.

| 명령 | 설명 |
|---|---|
| `auth register <minecraftName> <userName>` | Discord 계정 연결 없이 등록합니다. `use-username: false`이면 `userName` 인수를 생략합니다. |
| `auth delete <userName>` / `auth block <userName>` | 등록 삭제 / 삭제 후 재등록 차단 |
| `auth unblock <userName>` | 차단 해제 |
| `auth stop` / `auth start` | 등록 정지 / 재개 |
| `auth list` / `auth info <userName>` | 등록 목록 및 계정 정보 확인 |

모든 명령은 `darkforest.admin` 권한이 필요합니다. `uuid-mode: auto`는 서버의 `online-mode`를 따릅니다. 프록시 뒤에서 정품 UUID를 전달받는 경우 UUID 모드를 확인하고, 오프라인 모드에서 직접 등록할 때는 닉네임을 정확히 입력하세요.

### 이름 표시 및 데이터

- 기본 설정의 `auth.rename.minecraft: true`는 등록된 `userName`을 채팅 표시명·탭 목록·접속 메시지와 Bukkit 엔티티 표시 이름에 적용합니다. 마인크래프트 계정/프로필 이름 자체를 바꾸지는 않습니다. 현재 `username-pattern` 기본값은 영문·숫자·`_`·한글 2~16자이며, 표시명 변경은 해당 플레이어의 다음 접속 때 적용됩니다.
- `auth.rename.nametag: true`는 Paper 버전별 이름표 패킷 매핑을 사용합니다. Paper 서버에서는 버전과 일치하는 Paper JAR의 매핑이 있어야 머리 위 이름표 및 관련 패킷에도 이름을 반영할 수 있습니다. Spigot/Folia는 Bukkit 표시명 fallback을 사용하며 Paper 패킷 변환과 동작이 완전히 같지 않습니다. 매핑이 없거나 버전이 맞지 않으면 시작 로그에 경고가 남지만 나머지 인증 기능은 작동합니다.
- `plugins/Darkforest/info/users/<userName>.json`에는 계정 연결 정보가, `info/state.json`에는 차단 목록과 등록 정지 상태가 저장됩니다. 직접 수정한 뒤 `/darkforest reload auth`로 다시 읽습니다.

## 접속 종료 아바타

등록된 플레이어가 나가면 인벤토리와 체력을 저장하고 같은 스킨의 바닐라 Mannequin을 남깁니다. Libs Disguises는 필요하지 않습니다. 이 기능은 `config.yml`의 `avatar`에서 조정하며, Discord 인증을 사용하지 않는 서버는 `registered-only: false`로 설정할 수 있습니다.

- 주인이 다시 접속하면 아바타가 제거되고 저장된 상태가 복구됩니다. 서버 재시작 후에도 저장 데이터로 아바타를 복구합니다.
- 아바타는 공격받아 죽을 수 있으며, `death.kill-on-join`이 켜져 있으면 주인은 다음 접속 때 사망 처리됩니다. 드롭 위치와 `keepInventory` 게임 규칙 적용 여부도 `death`에서 설정합니다.
- 우클릭 GUI는 기본 45칸입니다. 1번 칸은 주인의 머리, 3~6번은 방어구, 8번은 왼손, 9~35번은 인벤토리, 36~44번은 핫바입니다. 아이템 복제 방지를 위해 일부 대량 이동 조작은 막힙니다.
- `gui.restrict-armor-slot`은 방어구 위치를 제한하고, `gui.binding-curse`는 귀속 저주 아이템을 잠급니다. `hitbox` 설정으로 누운 자세에서 공격 판정을 보조할 수 있습니다.
- 청크를 계속 유지하는 `keep-chunk-loaded: true`는 인원이 많은 서버에서 부하를 높일 수 있습니다. 운영 상황에 맞게 조정하세요.

아바타 저장 경로는 `plugins/Darkforest/info/avatars/<uuid>.json`입니다. 이 파일에는 오프라인 중인 플레이어 인벤토리 원본이 있으므로 임의로 지우거나 편집하지 마세요. 데이터가 손상된 경우 해당 플레이어의 접속이 차단될 수 있으며, 복구 후 `/darkforest reload avatar`를 실행합니다. 플러그인을 제거하기 전에 각 아바타 주인이 한 번 접속해 저장 상태를 복구하도록 하세요.

## 설정 파일 전체 목록

설정 파일은 주석을 포함한 기본 예제로 제공됩니다. 주석(`#`)은 설명일 뿐 YAML 값으로 읽히지 않으므로 필요한 값만 수정하고 주석은 자유롭게 유지하거나 보강할 수 있습니다.

| 서버 파일 | 조정 대상 |
|---|---|
| `config.yml` | 강화·랜덤 인챈트 on/off, 효과 등록, 엔드 일정·드래곤·엔드시티, 네더 화염, 워든 드롭, Discord 인증, 접속 종료 아바타, 게임룰 |
| `common.yml` | 강화·랜덤 인챈트 공통 파티클 on/off·표시 위치, 아이템 hover, 공통 소리와 비용 lore |
| `force/force.yml` | 강화 최대 단계·확률, 능력치 갱신 주기, 월드 제한, 최대 단계 연출, 아이템 lore, 강화 미리보기, GUI와 결과 메시지 |
| `force/items.yml` | 강화 가능한 재료 패턴·그룹과 그룹별 단계·확률 재정의 |
| `costs.yml` | 단계·그룹별 강화 비용, 환급률, 커스텀 재료, 보호 아이템과 적용 단계 |
| `enchant/enchant.yml` | 랜덤 인챈트 대상·가중치·레벨, 슬롯 증가, 저주, 굴리기·고정·해제 비용, GUI와 lore |
| `force/attributes/*.yml` (7개) | `attack-speed`, `damage-boost`, `mining-efficiency`, `projectile-count`, `max-health`, `armor`, `move-speed` 능력치와 그룹별 값 |
| `force/skills/*.yml` (14개) | `invulnerability-ignore`, `shield-delete`, `shield-break`, `armor-ignore`, `stun`, `double-drop`, `auto-pickup`, `thunder-strike`, `damage-immunity`, `damage-reduction`, `thorns`, `double-jump`, `unbreakable`, `life-steal` |
| `pack.yml` | 리소스팩 생성 형식, 원본 에셋 변환, zip 출력, 플레이어 전송 및 내장 호스팅 |
| `plugin.yml` | Paper 메타데이터, 자동 다운로드 라이브러리, 루트 명령어·별칭·기본 권한 (서버 설정용이 아님) |

`plugins/Darkforest/`의 `data.yml`, `info/`, `force/enhance-log.txt`, `pack/build/`, `pack/registry.yml`은 실행 중 생성·갱신되는 데이터입니다. `data.yml`에는 드래곤 처치에 따른 엔드 폐쇄 상태가, `info/`에는 인증 및 아바타 저장 데이터가 들어갑니다. `pack/registry.yml`은 글리프 코드포인트 배정 기록이므로 직접 삭제하지 마세요.

### 기본값 빠른 참조

아래 값은 JAR에 포함된 기본 YAML 템플릿 기준입니다. 서버의 YAML에서 키를 생략하면 이 기본값이 적용됩니다. 강화 단계별 효과를 자세히 바꾸려면 `force/attributes/`와 `force/skills/`의 실제 파일을 기준으로 조정하세요.

| 파일/기능 | 기본 동작 |
|---|---|
| `config.yml` | `force.enabled: true`, `enchant.enabled: true`, `debug: false`; 엔드는 서울 시간 매일 19:00부터 2시간 열림, 드래곤 체력 400·근접 피해 15; 네더 화염 규칙과 워든 드롭 활성화(드롭 확률 1%, 3시간 화염 저항); Discord 인증 활성화(OP 우회 꺼짐, `userName` 사용·게임 표시명·Discord 닉네임 변경 켜짐); 아바타 활성화(등록자만, 청크 유지); `keep-inventory: false`, `spawn-phantoms: false`, 탭 핑 표시 활성화. 인증을 쓰지 않을 때는 `auth.enabled: false`로 바꾸세요. |
| `common.yml` | 파티클/번개 연출은 꺼짐(`effects.enabled: false`), 아이템 hover 정보는 켜짐, 기본 선택 소리는 `ui.button.click`. |
| `force/force.yml` | 최대 10강, `on-fail` 확률 모드, 능력치 장비 검사 매 틱, 강화 모루 GUI 활성화. 1~5강 성공 확률은 100/90/80/70/60%, 6~10강은 50%; 6강부터 파괴 확률이 있으며 7~10강은 파괴되지 않은 실패가 단계 하락으로 처리됩니다. |
| `force/items.yml` | 검·창·도끼·도구·활/쇠뇌·방어구·겉날개·말/앵무조개 갑옷 등 17개 재료 그룹. 별도 `enabled`, `max-level`, `chances`를 지정하지 않은 그룹은 공통 설정을 따릅니다. |
| `costs.yml` | 강화 비용은 1~10강 모두 무료, 환급은 0%; 강화석/보호석 정의가 포함되지만 보호 기능은 꺼져 있습니다. 돈 비용은 Vault 연동이 없으면 사용할 수 없습니다. |
| `enchant/enchant.yml` | 책을 제외한 모든 재료가 대상, 슬롯은 1개에서 최대 8개, 슬롯 성장 확률은 고정 10%; 인챈트 가중치는 동일하고 레벨은 균등 무작위. 저주별 확률 0.1%, 굴리기는 청금석 1개+경험치 레벨 1, 고정은 5레벨부터 시작해 고정 횟수마다 2배, 해제는 비활성화. |
| `pack.yml` | 리소스팩 생성과 시작/리로드 시 빌드는 켜짐. `pack-format` 기본값은 75(대상 Minecraft 버전에 맞춰 조정), 접속 시 자동 전송과 내장 HTTP 호스팅은 꺼져 있습니다. |

강화 능력치의 기본 최대 단계 수치는 다음과 같습니다. 각 파일의 `targets`에서 그룹·단계·수치를 바꾸거나 `levels`로 단계별 값을 지정할 수 있습니다.

| 설정 파일 | 기본 대상 및 최대 단계 효과 |
|---|---|
| `attack-speed.yml` | 검 공격 속도 +100% |
| `damage-boost.yml` | 활/쇠뇌 원거리 피해 +100%, 도끼·창 근접 피해 +10, 철퇴 근접 피해 +50% |
| `mining-efficiency.yml` | 곡괭이·삽·괭이 채굴 효율 +100% |
| `projectile-count.yml` | 삼지창 추가 투사체 10개(퍼짐 6도, 추가 투사체 상한 30) |
| `max-health.yml` | 흉갑·레깅스·겉날개 최대 체력 +20(하트 10칸) |
| `armor.yml` | 투구 방어력 +5, 말·앵무조개 갑옷 방어력 +10 |
| `move-speed.yml` | 부츠 이동 속도 +50% |

특수 능력은 기본적으로 해당 장비의 최대 강화에서 해금됩니다. 기본 장비별 효과는 다음과 같습니다.

| 설정 파일 | 기본 대상과 효과 |
|---|---|
| `invulnerability-ignore.yml` | 검: 적중 후 대상 무적시간을 0틱으로 설정 |
| `shield-delete.yml`, `shield-break.yml` | 활/쇠뇌는 방패 삭제, 창은 방패 파괴 |
| `armor-ignore.yml` | 도끼: 대상 방어력 5 무시 |
| `stun.yml` | 철퇴: 대상 최대 체력의 30% 이상 피해 시 20틱 기절, 공격/상호작용 차단 |
| `double-drop.yml`, `auto-pickup.yml` | 곡괭이 광석·고대 잔해 및 괭이 작물 드롭 2배(확률 100%); 삽은 블록 드롭 자동 줍기 |
| `thunder-strike.yml` | 삼지창: 적중 시 번개와 추가 피해 6, 추가 투사체에는 미적용 |
| `damage-immunity.yml` | 겉날개 낙하/벽 충돌, 레깅스 화염/용암, 투구 익사 피해 면역 |
| `damage-reduction.yml`, `thorns.yml` | 말·앵무조개 갑옷 피해 25% 감소, 흉갑은 근접 피해 30% 반사 |
| `double-jump.yml` | 부츠: 공중 점프 도약, 수평 속도 1.2·수직 0.45, 재사용 20틱·피해 후 제한 30틱 |
| `unbreakable.yml`, `life-steal.yml` | 모든 강화 장비 내구도 소모 방지; 검은 적중마다 체력 2 회복 |

모든 개별 YAML의 옵션 주석에는 필드별 허용값과 기본값이 들어 있습니다. 전체 설정은 한꺼번에 덮어쓰지 말고 필요한 키만 수정하세요.

### 설정 반영과 기본값
- `/darkforest reload` 또는 `/darkforest reload all`: 공통 설정, 강화, 랜덤 인챈트, 리소스팩, 엔드/네더, Discord 인증, 아바타, 게임룰 설정을 다시 읽습니다.
- `/darkforest reload force`: 강화 설정, 아이템 그룹, 효과, 비용을 다시 읽습니다.
- `/darkforest reload enchant`: 랜덤 인챈트 설정과 활성 아이템 상태를 다시 읽습니다.
- `/darkforest reload pack`: 리소스팩 설정을 다시 읽습니다.
- `/darkforest reload end`: 공통 설정과 엔드/네더 동작을 다시 읽고 관련 반복 작업을 재시작합니다.
- `/darkforest reload auth`: 인증 설정과 등록 파일을 다시 읽고 디스코드 봇을 재시작합니다.
- `/darkforest reload avatar`: 공통 설정을 다시 읽고 아바타를 다시 소환합니다.
- `/darkforest reload gamerule`: 공통 설정을 다시 읽고 설정한 게임룰을 적용합니다.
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

그룹별 확률 값은 기본 `force.yml` 확률을 덮어씁니다. 확률 합계가 의도와 다르게 보이지 않도록 `/darkforest force info`와 GUI 미리보기로 실제 적용 값을 확인하세요.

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

능력치의 `mode`는 `percent`(기본 attribute 값에 비례해 증가) 또는 `flat`(수치를 그대로 더함)입니다. 특수 효과별 추가 키와 적용 방식을 포함한 예제는 각각의 `force/attributes/*.yml` 및 `force/skills/*.yml` 주석을 참고하세요. `config.yml`의 `registry.stats`, `registry.skills`에서 ID별로 효과를 끌 수 있습니다.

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
`costs.yml`의 내장 비용 타입은 `item`, `exp-level`, `exp-points`, `food`, `health`, `money`입니다. `money`는 Vault 경제 연동이 있어야 실제 사용할 수 있습니다. `items:` 아래 커스텀 아이템을 정의한 뒤 비용이나 보호석에서 해당 ID를 참조하고, `/darkforest force give <플레이어> <id> [수량]`으로 지급할 수 있습니다.

비용 단계 키는 목표 강화 단계이며, 항목이 없으면 비용이 없습니다. `default`에 전역 비용을 넣고 `groups` 아래 그룹별 비용으로 덮어쓸 수 있습니다. `refund`는 결과별 환급률(0~100%)입니다. `protections`는 파괴/하락 결과 때 보호 아이템을 소모해 결과를 단계 유지 실패로 바꿉니다. 해당 기능의 재료 비교 기준(`match`), 적용 단계(`levels`), 그룹(`groups`)을 주석과 함께 조정하세요.

### 아이템 lore와 GUI
`force/force.yml`의 `display`는 강화 단계 표기를 별 또는 숫자로 정하고, `lore.layout`은 아이템 lore에 붙는 블록의 순서를 정합니다. `lore.stats.mode`는 `custom`(사용자 템플릿) 또는 `minecraft`(바닐라 속성 툴팁 형태)입니다. `minecraft` 모드는 실제 능력치가 없는 투사체 수 같은 값도 `extra-lines`로 보일 수 있습니다. `lore.enabled: false`이면 단계 표기만 남기고 능력치/특수 능력 lore를 끕니다.

효과 줄 템플릿에서 자주 쓰는 값은 `<name>`, `<value>`, `<unit>`, `<level>`, `<max>`, `<req>`, `<group>`, `<id>`입니다. 그룹별 추가 단순 설정값도 `<ticks>`처럼 사용할 수 있습니다. 숫자 서식은 `<value:1:sign>`(소수 1자리, 양수에 `+`) 및 `<value:int>` 등을, 계산식은 `<math:'duration_ticks/20':1>` 형태를 사용합니다. 계산식은 `+ - * / % ( )`, `min`, `max`, `pow`, `floor`, `ceil`, `round`, `abs`를 지원합니다.

GUI의 `rows`는 1~6, `target-slot`과 각 GUI 아이템 `slot`은 0부터 시작하는 슬롯 번호입니다. `filler`, `target-empty`, `info`, `anvil`, `decorations`의 재료·이름·lore·툴팁을 바꿀 수 있습니다. 배경 GUI는 `pack/ui/force/<이름>.png` 에셋과 리소스팩이 필요합니다.

### 엔드·네더·리소스팩
- `config.yml`의 엔드 스케줄은 `FIXED`, `DAILY`, `WEEKLY`, `MONTHLY`를 지원합니다. 하나라도 현재 열려 있는 스케줄이 있으면 엔드가 열립니다. `end-access.enabled: false` 또는 유효 스케줄이 없으면 일정 제한 없이 열립니다. 단, 드래곤 처치로 저장된 폐쇄 상태는 별도이며 `/darkforest end reopen`으로 해제해야 합니다. 시간대는 `timezone`으로 지정합니다.
- `config.yml`의 `dragon`에서 체력, 근접 공격 피해, 브레스, 번개·졸개·포효·운석 스킬을 조정하고, `end-close`에서 드래곤 처치 후 엔드 폐쇄 시점을 설정합니다. `end-city`, `nether-fire`, `warden-drop`도 같은 파일에서 관리합니다.
- 리소스팩 원본은 `plugins/Darkforest/pack/`에 둡니다. 경로 첫 폴더가 `pack.yml`의 `types` 키와 연결됩니다. 예: `pack/ui/force/classic.png` → `type: ui`, `path: force/classic`.
- `/darkforest pack sample`로 예제 에셋을 만들고, `/darkforest pack build`로 zip을 생성합니다. 플레이어에게 보내려면 외부 URL을 설정하거나 `pack.yml`의 내장 `host`를 켜고, `send.enabled`로 자동 전송을 설정합니다. 방화벽/포트포워딩과 공개 URL 설정에 유의하세요.

## 랜덤 인챈트 시스템

`config.yml`의 `enchant.enabled`가 켜져 있으면 인챈트 테이블을 열 때 바닐라 대신 랜덤 인챈트 GUI를 표시합니다. 개별 규칙은 `enchant/enchant.yml`에서 설정합니다. 해당 파일의 주석에는 필드별 설명과 수식 문법이 포함되어 있습니다.

### 동작 방식

- `items.include`와 `items.exclude`는 재질 이름 패턴으로 대상 아이템을 결정합니다. 기본값은 책을 제외한 모든 재질이며, 해당 아이템에 적용할 수 있는 활성 인챈트가 하나 이상 있어야 합니다.
- 아이템마다 인챈트 슬롯이 있으며 처음에는 `count.initial`(기본 1)개입니다. 굴릴 때마다 `count.growth`의 수식·표·고정 확률로 슬롯 증가를 판정하고, `count.max`까지 확장할 수 있습니다. 새 슬롯은 기본적으로 다음 굴리기부터 사용됩니다.
- 굴리면 고정하지 않은 인챈트는 제거되고 사용 가능한 슬롯 수만큼 다시 선택됩니다. 고정한 인챈트는 유지되며, 인챈트 풀과 레벨 분포는 `enchants.default`, `enchants.list`, `levels`에서 제어합니다.
- 저주는 일반 인챈트와 별도로 저주별 확률로 판정됩니다. `permanent-lock: true`이면 일반 굴림이나 GUI 고정 해제로 제거되지 않지만, 관리자는 `/darkforest enchant unlock <인챈트>`로 강제 해제할 수 있습니다. 운영 서버에서는 `curses` 확률과 `max-per-roll`을 신중히 조정하세요.
- `roll.costs`는 굴릴 때, `lock.costs`는 인챈트를 고정할 때 소모됩니다. 비용은 아이템·경험치·음식·체력·Vault 돈 및 등록된 비용 타입을 지원하며 수식과 비용 증가 규칙을 설정할 수 있습니다. 고정 해제는 기본 비활성화(`unlock.enabled: false`)입니다.
- `restrictions.worlds`에서 월드 허용/차단 목록을 정하고, `gui` 및 `lock-gui`에서 창·슬롯·아이콘·문구를 바꿀 수 있습니다. 설정 문구는 MiniMessage 형식, 슬롯 번호는 0부터 시작합니다.

### 인챈트 명령어

| 명령어 | 권한 | 설명 |
|---|---|---|
| `/darkforest enchant open` | `darkforest.use` | 랜덤 인챈트 창을 엽니다. |
| `/darkforest enchant info` | 없음 | 손에 든 아이템의 슬롯, 굴린 횟수, 고정 상태와 다음 슬롯 확률을 확인합니다. |
| `/darkforest enchant settings <항목> [값]` | `darkforest.admin` | 주요 설정을 확인하거나 수정합니다. |
| `/darkforest enchant setmax <수>` | `darkforest.admin` | 최대 슬롯 수를 조정합니다. |
| `/darkforest enchant roll`, `setslots`, `lock`, `unlock`, `clear` | `darkforest.admin` | 관리자 테스트 및 아이템 상태 관리 명령입니다. `lock <인챈트> [permanent]`로 손에 든 아이템의 인챈트를 고정할 수 있습니다. |

`/darkforest reload enchant`는 설정을 다시 읽고 활성 아이템 상태를 갱신합니다. 설정 예시의 명령어도 `/darkforest enchant ...`를 기준으로 작성되어 있습니다.

## 명령어와 권한

| 명령어 | 권한 | 설명 |
|---|---|---|
| `/darkforest force open` | `darkforest.use` | 플레이어가 강화 GUI를 엽니다. |
| `/darkforest force give <플레이어> <id> [수량]` | `darkforest.admin` | 커스텀 강화 재료를 지급합니다. |
| `/darkforest force refresh`, `setlevel`, `info` | `darkforest.admin` | 손에 든 아이템 lore 갱신, 강화 단계 설정, 적용 능력치와 다음 확률 확인. |
| `/darkforest enchant ...` | 하위 명령에 따라 다름 | [랜덤 인챈트](#랜덤-인챈트-시스템) GUI 및 관리 명령입니다. |
| `/darkforest end [status\|reopen\|settings]` | `reopen`은 관리자, `status`는 전체 | 엔드 상태 확인, 드래곤 처치 후 폐쇄 해제, 엔드 설정 관리. |
| `/darkforest pack <build\|info\|glyphs\|sample\|send>` | `darkforest.admin` | 리소스팩 생성·정보·글리프·예제·전송 관리. |
| `/darkforest auth <register\|delete\|block\|unblock\|stop\|start\|list\|info>` | `darkforest.admin` | [디스코드 인증](#디스코드-인증) 관리. |
| `/darkforest reload [all\|force\|enchant\|pack\|end\|auth\|avatar\|gamerule]` | `darkforest.admin` | 설정을 다시 읽습니다. 인수를 생략하면 전체 리로드입니다. |

Paper에 등록된 루트 명령은 `/darkforest`이며 `/df`, `/game`, `/gm`은 같은 명령의 별칭입니다. 예를 들어 `/df force open`과 `/darkforest force open`은 같습니다. 별도 `/force`, `/end`, `/auth`, `/renchant` 명령은 등록되어 있지 않습니다. 대부분의 명령은 탭 완성을 지원합니다. 기본 권한은 `darkforest.admin`과 `enderedit.admin`이 OP, `darkforest.use`는 전체 사용자, `enderedit.bypass`는 OP입니다.

## 확장 API

기존 확장 API는 `io.github.lumpq.darkforest.force.api`와 `io.github.lumpq.darkforest.enchant.api`입니다. 공개 `ForceApi`·`EnchantApi` facade는 내부 엔진 구현으로 위임합니다. 애드온은 `darkforest-api` 하나를 `compileOnly` 의존성으로 선언해 정적 API, 확장 타입, 이벤트, 비용 계약까지 컴파일할 수 있습니다. `plugin.yml`에는 `depend: [Darkforest]`를 선언하고, API 및 core 클래스를 애드온 JAR에 포함하지 말고 서버에는 Darkforest 플러그인 JAR만 설치합니다.

`io.github.lumpq.darkforest.api.DarkforestApi`는 Bukkit `ServicesManager`에서 찾는 서비스 계약이며 `find()`가 `Optional<DarkforestApi>`를 반환합니다. `force()`와 `enchant()`는 안정적인 조회/조작 인터페이스를 제공합니다. 기존 정적 `ForceApi`·`EnchantApi`, 확장 타입과 이벤트는 호환성을 위해 공개 서명과 패키지를 유지합니다. `darkforest-api` artifact는 이 레거시 공개 서명에 필요한 `darkforest-core`와 `darkforest-common`을 컴파일 의존성으로 사용하며, 배포 워크플로가 세 artifact를 같은 버전으로 발행합니다.

### GitHub Packages에서 API 사용하기

GitHub Release를 `v1.0.0`처럼 발행하면 GitHub Actions가 `darkforest-api`, `darkforest-core`, `darkforest-common`을 `1.0.0` 버전으로 GitHub Packages에 발행합니다. 최초 Release가 생성되기 전에는 해당 버전을 내려받을 수 없습니다. 외부 애드온 빌드에는 API를 `compileOnly`로만 추가하고, 서버에는 플랫폼에 맞는 Darkforest 플러그인 JAR을 별도로 설치해야 합니다.

GitHub Packages 접근용 토큰을 쓰는 경우 GitHub 계정명과 `read:packages` 권한이 있는 Personal Access Token (classic)을 빌드 환경의 Gradle 속성 `gpr.user`, `gpr.key` 또는 환경 변수 `GITHUB_ACTOR`, `GITHUB_TOKEN`으로 전달하세요. 비밀 토큰을 저장소의 `build.gradle.kts`나 커밋되는 `gradle.properties`에 직접 넣지 마세요. GitHub Actions의 발행은 workflow 권한 `packages: write`가 있는 `GITHUB_TOKEN`을 사용합니다.

```kotlin
repositories {
    maven {
        name = "GitHubPackages"
        url = uri("https://maven.pkg.github.com/snow1026/Darkforest")
        credentials {
            username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR") ?: ""
            password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN") ?: ""
        }
    }
}

dependencies {
    compileOnly("io.github.lumpq:darkforest-api:1.0.0")
    // 애드온을 대상으로 하는 서버 버전에 맞춰 지정합니다.
    compileOnly("io.papermc.paper:paper-api:26.4.build.+")
}
```

`plugin.yml`에 Darkforest를 런타임 의존성으로 선언하면 API 클래스 로딩 순서가 보장됩니다.

```yaml
depend: [Darkforest]
```

저장소에서 직접 API를 수정하는 멀티 프로젝트 애드온은 Maven 좌표 대신 `compileOnly(project(":darkforest-api"))`를 사용할 수 있습니다.

```java
import io.github.lumpq.darkforest.api.DarkforestApi;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class AddonExample {
    public void inspect(Player player) {
        DarkforestApi api = DarkforestApi.find().orElseThrow();
        ItemStack item = player.getInventory().getItemInMainHand();
        int level = api.force().level(item);
    }
}
```

### 공개 API 요약
- 아이템 조회/수정: `ForceApi.isEnhanceable(item)`, `getLevel(item)`, `setLevel(item, level)`, `maxLevel(item)`, `refreshLore(item)`.
- 효과 등록/조회: `registerStat`, `registerSkill`, `stat(id)`, `skill(id)`, `stats()`, `skills()`. ID는 전역으로 고유해야 합니다.
- 비용 확장: `registerCostType` / `unregisterCostType`, `costType(id)`, `costTypes()`, `costEnabled(type)`.
- lore 확장: `registerLorePlaceholder(owner, name, function)` 및 `registerLoreSection(owner, name, section)`.
- 장착/투사체 정보: `equipped(entity)`, `naturalSlot(material)`, `launchInfo(projectile)`, `handleLaunch(...)` 등.
- 설정 갱신: `reloadAll()`. 외부 플러그인이 종료되면 해당 플러그인이 등록한 효과·비용·lore 요소는 자동 정리됩니다.
- 이벤트: `ForceEnhanceEvent`는 비용 차감 전 발생하며 취소, 취소 메시지 설정, 이번 시도의 확률 변경이 가능합니다. `ForceEnhancedEvent`는 결과 처리 후 발생하는 읽기 전용 알림이며 퀘스트/통계/보상 연동에 적합합니다. 파괴 결과에도 파괴 전 아이템 복사본이 포함됩니다.

### 랜덤 인챈트 API

`EnchantApi`는 인챈트 기능 활성화 상태, 아이템 대상 여부, 슬롯·굴림 횟수·고정 목록 조회와 슬롯 설정, 인챈트 고정/해제/초기화 및 lore 갱신을 제공합니다. `EnchantApi.roll(item)`은 아이템을 직접 변경하지만 비용을 차감하지 않으므로, 플레이어에게 일반 굴리기를 제공할 때는 GUI 흐름이나 비용 처리를 별도로 고려해야 합니다.

GUI에서 굴리거나 고정/해제할 때 `EnchantRollEvent`와 `EnchantLockEvent`가 비용 차감 전에 발생하며 취소할 수 있습니다. 작업이 끝난 뒤에는 `EnchantRolledEvent` 또는 `EnchantLockedEvent`가 발생합니다. `EnchantApi`의 직접 조작 메서드는 비용과 GUI 이벤트를 우회하므로 필요한 검증·처리를 애드온에서 직접 해야 합니다. 공유 비용 API는 `io.github.lumpq.darkforest.common.cost.CostType`입니다. `CostType` 구현체의 `id()`, `owner()`, `parse(ConfigurationSection, CustomItems)`로 비용 항목을 만들고, 반환한 `CostEntry`에서 보유 확인·차감·환급을 구현합니다. 등록한 타입은 `costs.yml`과 `enchant/enchant.yml`에서 함께 사용할 수 있습니다.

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

`AttributeStat`은 공격력·이동 속도 같은 Bukkit `Attribute`를 추가하는 간단한 방법입니다. 애드온 JAR의 `src/main/resources/force/attributes/addon-damage.yml`에 상세 설정을 포함하면 최초 등록 시 Darkforest 데이터 폴더의 같은 경로로 복사됩니다. 예:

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

이 능력치의 설정은 애드온 JAR의 `src/main/resources/force/attributes/addon-damage-reduction.yml`에 둡니다. 여기서는 흉갑 그룹에서 최대 강화 시 피해를 15% 줄이는 예입니다.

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

이 클래스는 애드온의 `onEnable()`에서 `ForceApi.registerSkill(new ExampleSkill(this))`로 등록하고, `src/main/resources/force/skills/addon-example.yml`에 대상 그룹/해금 단계/설정값을 둡니다. `ForceEffect`를 직접 상속하기보다 `ForceStat` 또는 `ForceSkill`을 사용하세요. 효과별 `targets.<그룹>`의 숫자·문자열·불리언 값은 `Active`의 `binding().params()`와 lore 치환자에서 접근할 수 있으며, `parseSettings`를 구현하면 사용자 정의 설정 객체를 `Active.settings(...)`로 전달할 수 있습니다.

### 비용 타입과 이벤트
- 사용자 비용 타입은 `CostType`을 구현해 `id()`, `owner()`, `parse(ConfigurationSection, CustomItems)`를 제공하고 `ForceApi.registerCostType(...)` 또는 `EnchantApi.registerCostType(...)`로 등록합니다. 반환하는 `CostEntry`는 표시명/수량, 보유 확인(`has`), 차감(`take`), 보유량 표시(`haveText`), 선택적 환급(`refund`)을 구현합니다. YAML에서는 `type: <등록한 id>`를 사용합니다.
- 강화 시도 전에는 `ForceEnhanceEvent`에서 `getPlayer()`, `getItem()`, `getRule()`, `getLevel()`, `getTarget()`, `getChance()`를 읽고 `setCancelled(...)`, `setCancelMessage(...)`, `setChance(...)`를 사용할 수 있습니다. 아이템은 복사본으로 제공됩니다.
- 강화 직후 `ForceEnhancedEvent`는 `getFromLevel()`, `getToLevel()`, `getResult()`, `isProtectedUsed()`를 제공합니다. 결과 종류는 `Force.Result`의 `SUCCESS`, `FAIL`, `DOWN`, `DESTROY`입니다.

## 모듈 및 플랫폼 설계

현재 Gradle 하위 프로젝트는 다음과 같습니다.

| 모듈 | 역할 |
|---|---|
| `darkforest-common` | 서버 API에 의존하지 않는 수식·비용 스케일링·인챈트 확률 계산과 테스트. API POM의 전이 컴파일 의존성으로 함께 발행합니다. |
| `darkforest-api` | `DarkforestApi` 서비스 계약과 `ForceApi`·`EnchantApi` facade. 애드온은 이 artifact 하나를 컴파일 의존성으로 사용하고, 기존 공개 서명에 필요한 `darkforest-core`·`darkforest-common`은 전이 의존성으로 가져옵니다. |
| `darkforest-core` | 게임 기능·Force/Enchant 엔진과 공개 확장 타입/이벤트. Paper/Spigot/Folia variant가 플랫폼 API에 맞춰 같은 기능 소스를 컴파일하며 API의 전이 의존성으로 발행됩니다. |
| `darkforest-core:spigot`, `darkforest-core:folia` | Spigot 1.21.11 및 Folia 1.21.11 API 검증용 variant. Folia 스케줄러는 런타임에서 지역/엔티티 scheduler로 연결합니다. |
| `darkforest-plugin` | 플러그인 bootstrap, 리소스, 기본 Paper JAR, Paper 버전별 JAR 및 Spigot/Folia 배포 JAR을 조립합니다. |
| `mappings` | 이름표 패킷 SPI, exact-version `ServiceLoader` registry, 공통 Paper/Netty 송신 어댑터와 packet 변환기. |
| `mappings:paper:*` | Paperweight dev bundle을 사용하는 버전별 provider; JAR마다 정확히 하나를 포함합니다. |

이름표 사용자명 치환은 공통 코드에서 NMS packet을 반사적으로 복제하고, Paperweight 모듈은 서버 버전별 provider를 등록합니다. 각 버전의 코어와 provider 컴파일은 통과했으나 실서버에서 packet shape·접속·이름표 동작은 아직 검증하지 않았으므로 배포 전 서버 smoke test가 필요합니다. 신규 계약 구현은 Bukkit `ServicesManager`로 등록되며, 기존 정적 API 구현은 호환성 때문에 core에 유지됩니다.

Spigot/Folia 산출물은 `Darkforest-<version>-spigot-1.21.11.jar` 및 `Darkforest-<version>-folia-1.21.11.jar`로 별도 생성됩니다. Spigot에서는 ArmorStand 기반 아바타와 Bukkit 표시명 fallback을 사용하므로 Paper Mannequin의 실제 플레이어 스킨·자세 및 Paper 이름표 패킷 변환과 완전히 동일하지 않습니다. Folia 스케줄링은 전역·지역·엔티티·비동기 scheduler 어댑터를 사용하며 공유 아바타 GUI는 동시 편집을 방지하기 위해 한 명만 열 수 있습니다.

Spigot/Folia 코어와 패키징은 컴파일 검증했지만 실제 서버에서 로그인·전투·GUI·종료/리로드 동작은 아직 smoke test하지 않았습니다. 특히 플러그인 추가 기능과 서버 버전별 Adventure 런타임 호환성은 대상 서버에서 확인한 뒤 운영 배포하세요. Paper 이름표 패킷 매핑은 Paper 산출물에만 포함됩니다.

## 코드 구성

| 소스 경로 | 책임 |
|---|---|
| `darkforest-core/src/main/java/io/github/lumpq/darkforest/Darkforest.java` | 플러그인 시작/종료, 내장 효과 등록, 리스너·반복 작업·명령어 초기화 |
| `auth/` | Discord 봇(JDA), 계정 등록·저장, 접속 차단, 게임 내 이름 변경 및 매핑 어댑터 이름표 연결 |
| `avatar/` | 접속 종료 플레이어의 인벤토리·체력 저장, 마네킹 복구와 상호작용 GUI |
| `command/` | `/darkforest` 라우팅, 리로드 및 탭 완성 |
| `enchant/` | 랜덤 인챈트 슬롯·가중치·저주·비용, 인챈트 GUI와 공개 API/이벤트 |
| `force/Force.java`, `ForceConfig.java` | 강화 설정 로드, 단계/PDC, 확률 판정, 메시지·효과·로어 갱신 |
| `force/ForceGui.java`, `ForceCommand.java` | 강화 GUI 이벤트 |
| `force/api/` 및 `force/api/event/` | 애드온 확장 인터페이스, 효과 모델, API 및 강화 이벤트 |
| `force/cost/` | 비용 타입 구현, 비용 검사/차감/환급, 커스텀 아이템과 보호석 |
| `common/cost/` | 강화·랜덤 인챈트가 공유하는 비용 파서, 비용 타입 등록소와 비용 처리 |
| `force/engine/` | 장비 능력치 주기 처리, 접속 시 처리, 투사체 강화 정보 기록 |
| `force/stat/`, `force/skill/` | 내장 능력치 7종과 특수 능력 구현 |
| `force/lore/` | MiniMessage lore 템플릿, 숫자/수식 파싱, 바닐라 속성 툴팁 및 GUI 미리보기 |
| `game/ender/` | 엔드 일정·출입·드래곤 처치/부활/스킬·관리 명령 |
| `game/nether/` | 시간 문자열 파싱과 네더 화염 규칙 |
| `pack/` | 이미지·아이템·사운드 에셋 변환, 글리프 관리, zip 생성·호스팅·전송 |
| `darkforest-plugin/src/main/resources/` | 사용자 기본 YAML, `plugin.yml`, 효과별 예제 설정 |
| `darkforest-core/src/test/` | JUnit 테스트 |

## 개발 및 검증

- Java toolchain은 `darkforest-core/build.gradle.kts`와 `darkforest-plugin/build.gradle.kts`에서 25로 지정됩니다. 서버 API 의존성은 compile-only로 사용합니다.
- 테스트는 JUnit 5이며 `.\gradlew.bat test`로 실행합니다. 패키징은 `.\gradlew.bat build`이며, 서버 실행은 `.\gradlew.bat :darkforest-plugin:runServer`입니다.
- 개별 플랫폼 JAR은 `:darkforest-plugin:spigotJar`, `:darkforest-plugin:foliaJar` 및 기존 Paper 조립 작업으로 생성됩니다.
- `.github/workflows/publish-api.yml`은 GitHub Release 발행 시 또는 수동 실행 시 API와 컴파일 의존 artifact를 GitHub Packages에 공개합니다. Release 태그의 `v` 접두사는 제거되어 Maven 버전이 되며, 수동 실행은 `version` 입력을 받습니다.
- 변경 후 YAML 들여쓰기와 재료/그룹 ID를 확인하고 서버 로그에서 설정 파싱 경고를 살펴보세요. 운영 서버 설정을 바꾸기 전에 백업하고, 게임 내 `/darkforest force info`, `/darkforest end status`, `/darkforest pack info`로 반영 여부를 확인하세요.
