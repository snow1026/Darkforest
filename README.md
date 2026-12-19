# Darkforest

Paper 서버용 장비 강화·랜덤 인챈트·엔드/네더 규칙·리소스팩·디스코드 인증·가문·접속 종료 아바타 플러그인입니다. Paper 1.21.9–1.21.11 및 26.1.1, 26.1.2, 26.2–26.4를 통합 JAR로 지원하며, 강화·인챈트 설정과 애드온용 API도 제공합니다.

## 목차
- [요구 사항 및 설치](#요구-사항-및-설치)
- [디스코드 인증](#디스코드-인증)
- [가문 시스템](#가문-시스템)
- [접속 종료 아바타](#접속-종료-아바타)
- [설정 파일 전체 목록](#설정-파일-전체-목록)
- [운영자 설정 가이드](#운영자-설정-가이드)
- [랜덤 인챈트 시스템](#랜덤-인챈트-시스템)
- [명령어와 권한](#명령어와-권한)
- [확장 API](#확장-api)
- [모듈 및 Paper 버전 설계](#모듈-및-paper-버전-설계)
- [코드 구성](#코드-구성)
- [개발 및 검증](#개발-및-검증)

## 요구 사항 및 설치

- Paper 전용 통합 JAR 하나가 1.21.9, 1.21.10, 1.21.11, 26.1.1, 26.1.2, 26.2, 26.3, 26.4를 지원합니다. 실행 중 Minecraft 버전은 Paper API로 확인하고 해당 버전의 기능별 adapter와 NMS name-tag provider를 선택합니다.
- Java: 빌드에는 JDK 24와 JDK 25가 필요합니다(1.21.x Paperweight mappings는 24, core/26.x는 25 toolchain 사용). 1.21.x Paper 서버는 Java 21 이상, 26.x Paper 서버는 Java 25 이상으로 실행하세요.
- 빌드: 저장소 루트에서 `:darkforest-plugin:build` Gradle task를 실행합니다.
- 설치: `darkforest-plugin/build/libs/Darkforest-1.0.0-SNAPSHOT.jar` 하나를 `plugins/`에 복사하고 서버를 재시작합니다.
- 선택 연동: Vault와 호환 경제 플러그인은 강화/인챈트에서 `money` 비용을 쓸 때 필요합니다. 버전별 NMS 이름표 provider는 통합 JAR에 포함됩니다.
- 첫 실행: JDA와 필요한 Adventure 라이브러리는 통합 플러그인 JAR에 포함됩니다. 디스코드 인증을 사용할 때는 서버의 Discord 네트워크 연결이 필요합니다.

플러그인이 처음 실행되면 기능별 기본 설정을 `plugins/Darkforest/`에 생성합니다. `config.yml`은 기능 스위치만 보관하며, 구버전 설정이나 데이터 파일은 새 경로로 자동 이관되지 않습니다. 업데이트 전에 백업하고, 필요한 설정값과 사용자 데이터를 새 형식·경로로 직접 옮기세요. `plugin.yml`은 명령어·권한 등 빌드에 포함되는 메타데이터이며 서버 설정 파일이 아닙니다.

> **처음 설치할 때:** `auth.yml`의 `auth.enabled` 기본값은 `true`이고 `auth.bypass-ops`는 `false`입니다. 따라서 미등록 OP도 접속이 거부됩니다. Discord 봇과 관리자 역할을 설정하거나, 콘솔에서 `/darkforest auth register <minecraftName> <userName>`로 관리자 계정을 먼저 등록하세요. 인증 없이 운영하려면 `auth.yml`에서 `auth.enabled: false`로 바꾸고 설정을 다시 읽습니다.

## 디스코드 인증

디스코드에 등록된 플레이어만 접속을 허용할 수 있습니다. 인증은 `auth.yml`의 `auth.enabled`로 켜고 끄며 기본값은 `true`입니다. `bypass-ops: true`이면 OP는 미등록 상태로도 접속할 수 있습니다.

### Discord 봇 준비

1. [Discord Developer Portal](https://discord.com/developers/applications)에서 애플리케이션과 봇을 만들고 토큰을 발급합니다.
2. OAuth 초대 링크에 `bot` 및 `applications.commands` scope를 포함하고 봇을 대상 서버에 초대합니다.
3. 봇에 채널 보기·메시지 보내기 권한을 부여합니다. 닉네임 변경이나 역할 지급을 쓸 경우 `Manage Nicknames` 및 `Manage Roles` 권한도 부여합니다.
4. 봇 역할을 변경 대상 멤버와 지급할 역할보다 위로 이동합니다. 서버 소유자의 닉네임은 봇이 바꿀 수 없습니다.
5. 개발자 모드에서 서버 ID를 복사하고 `auth.yml`의 `auth.discord.token`, `guild-id`를 설정합니다. 토큰은 비밀번호처럼 취급하고 공개 저장소나 로그에 올리지 마세요.
6. 기본 `commands.prefix: "/"`는 Discord 슬래시 명령어를 사용합니다. `!` 등 다른 접두사를 쓰면 Bot 설정의 **Message Content Intent**도 활성화해야 합니다.
7. `/darkforest reload auth`를 실행하거나 서버를 재시작합니다. 디스코드 인증을 사용할 때는 서버가 Discord에 연결할 수 있어야 합니다.

`command-channel-id`를 지정하면 해당 채널에서만 일반 사용자의 등록 명령을 허용합니다. `register-role-ids`가 비어 있지 않으면 그 역할이 있는 멤버만 등록할 수 있습니다. `admin-role-ids`에 지정한 역할 또는 Discord `ADMINISTRATOR` 권한이 있으면 관리 명령을 사용할 수 있으며, 관리자는 채널·등록 역할·계정당 등록 수 제한의 영향을 받지 않습니다. `auth.max-per-discord`는 Discord 계정당 허용 등록 수이며 기본값은 `1`, `0`은 무제한입니다. `registered-role-id`는 등록 성공 시 지급할 선택 역할입니다.

### Discord 명령어

기본 접두사 `/`를 사용할 때의 기본 명령입니다. 이름은 `auth.yml`의 `auth.commands`에서 바꿀 수 있습니다.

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
- `auth.rename.nametag: true`는 지원 Paper 버전별 NMS provider를 사용합니다. 시작할 때 Paper API에서 Minecraft 버전을 가져와 일치하는 provider를 선택하며, 지원 버전이 아니면 매핑 기능만 시작하지 못합니다.
- 인증된 계정은 서버 whitelist 목록에 추가되지만, 플러그인이 `server.properties`의 `white-list=true`를 자동으로 켜지는 않습니다. 등록 삭제·차단 시 whitelist 항목도 자동 제거되지 않으므로, whitelist를 강제하거나 인증을 끌 때는 필요에 따라 `/whitelist remove <minecraftName>`으로 정리하세요.
- `plugins/Darkforest/info/user/<uuid>.json`에는 Minecraft UUID/이름, 표시 이름, Discord ID·이름·닉네임, 등록 시간·등록자와 세션별 유저 평가 점수·평균이 저장됩니다. `info/state.json`에는 차단·삭제 기록과 등록 정지 상태가 저장됩니다. 기존 `info/users/` 파일은 자동으로 읽거나 옮기지 않으므로 필요한 경우 서버를 업데이트하기 전에 직접 새 형식으로 옮기세요. 이 파일에는 개인 식별 정보와 익명 평가 기록이 있으므로 백업을 보호하세요.

## Discord 유저 평가

`evaluation.yml`의 `evaluation.enabled`와 `auth.yml`의 `auth.enabled`를 켜고 Discord 봇을 설정하면 OP/`darkforest.admin` 또는 Discord 관리자 역할/`ADMINISTRATOR` 권한자가 `/df evaluation start` 또는 Discord `/평가시작`으로 평가를 시작할 수 있습니다. 모든 인증 등록자에게 Discord 계정을 연결해야 하며, 평가 시작 전에 `evaluation.discord.result-channel-id`에 결과를 게시할 텍스트 채널 ID를 지정하세요. 시작할 때 `유저평가` 카테고리와 인증된 Discord 계정별 비공개 읽기 전용 채널을 만들고, 평가자는 버튼으로 본인을 제외한 인증 등록자 각각의 체력·공격력·지능·예능감을 1~5점으로 평가합니다. 점수마다 평가자 UUID와 세션별 평균이 평가 대상자의 `info/user/<uuid>.json`에 저장되며, 봇 메시지는 평가자를 공개하지 않습니다. 모든 투표가 끝나면 지정한 결과 채널에 사용자별 이름·마인크래프트 이름·프로필 이미지와 항목별 평균 점수(별점)를 게시한 뒤 평가 채널과 카테고리를 삭제합니다. 카테고리·채널 이름, 결과 채널 ID, 명령 이름, 항목 이름, 메시지 양식은 `evaluation.yml`에서 바꿀 수 있습니다.

## 가문 시스템

가문은 `auth.enabled: true`일 때만 사용할 수 있으며, 리더와 멤버 이름은 인증 저장소의 `userName`과 대소문자 구분 없이 연결됩니다. 미등록 사용자는 가문에 넣을 수 없고, 한 인증 계정은 한 가문에만 소속될 수 있습니다. 게임 내 가문 명령은 조회를 포함해 전부 OP 또는 `darkforest.admin` 권한이 필요합니다.

`family.yml`의 `family.require-membership`은 기본 `true`이며, 가문에 속하지 않은 인증 사용자의 접속을 거부합니다. 기존 사용자도 접속 전에 가문에 추가해야 합니다. `family.nether.enabled`가 켜져 있으면 가문별 Nether 월드로 포털 이동이 분리되고, `family.skin.follow-leader`는 접속 시 멤버에게 리더의 스킨을 적용합니다. `family.discord.enabled`를 켜면 가문별 비공개 카테고리·텍스트·음성 채널이 생성되고 Discord ID가 등록된 멤버에게만 권한이 부여되며, 가입 시 텍스트 채널에 알림을 보냅니다. 이름 형식과 알림 문구는 `family.yml`에서 바꿀 수 있습니다.

`world.border.size`는 월드 경계의 지름이며 기본 `40000`, 중심 `(0, 0)`일 때 X/Z 좌표 `-20000`부터 `20000`까지 허용합니다. `world.compass`는 기본적으로 플레이어가 있는 월드의 `(0, 0, 0)`을 나침반 목표로 설정합니다. 설정 변경 후 `/darkforest reload world`를 실행하면 기존 월드에도 즉시 적용됩니다.

| 게임 명령 | 설명 |
|---|---|
| `family create <familyName> [leaderName]` | 빈 가문을 만들거나 인증 사용자 한 명을 리더로 지정합니다. |
| `family remove <familyName>` | 가문과 소속 정보를 삭제합니다. |
| `family member <familyName> <memberName>` | 멤버를 추가합니다. 현재 리더를 지정하면 리더를 멤버로 강등합니다. |
| `family leader <familyName> <leaderName>` | 리더가 없는 가문에만 리더를 지정합니다. |
| `family kick <familyName> <memberName>` | 일반 멤버를 가문에서 추방합니다. 리더는 먼저 `member` 명령으로 강등해야 합니다. |
| `family list` / `family info <familyName>` | 가문 목록과 상세 정보를 조회합니다. |
| `family settings prefix <familyName> <MiniMessage>` | 가문 접두사를 설정합니다. `none` 또는 `-`는 접두사를 비웁니다. |
| `family settings description <familyName> <text>` | 가문 소개를 설정합니다. |
| `family settings max-members <familyName> <count>` | 가문별 최대 인원 한도를 지정합니다. `0`은 무제한입니다. |

Discord 슬래시 명령은 Discord 명령 이름 제한에 맞춰 `/family create`, `/family create-empty`, `/family create-for-leader`, `/family member`, `/family settings` 등으로 제공됩니다. `/family settings`에서 `prefix`, `description`, `max-members`를 선택해 가문 설정을 변경할 수 있습니다. `/family create-for-leader <leadername>`은 `leadername`을 가문 이름과 리더 이름으로 사용합니다. 기존 메시지 명령 모드에서는 `가문 생성 <leaderName>` 및 `가문 설정 접두사 <familyName> <MiniMessage>`처럼 설정된 명령 접두사와 함께 사용할 수 있습니다. Discord의 모든 가문 명령은 `auth.discord.admin-role-ids`에 등록된 역할 또는 `ADMINISTRATOR` 권한이 필요합니다.

`family.yml`의 `family` 섹션에서 시스템 사용 여부, 전역 기본 인원 제한, 새 가문의 접두사·소개·인원 제한, 표시 형식을 설정할 수 있습니다. `default-max-members: -1`은 `max-members`를 상속하고 `0`은 무제한입니다. `display-format`은 `<prefix>`와 `<name>`을 지원하는 MiniMessage 형식입니다. 가문별 실제 리더·멤버·설정 데이터는 기존 저장 형식에 따라 `plugins/Darkforest/family/<familyName>.json`에 보존됩니다. 가문 접두사는 인증 이름 변경이 적용되는 채팅·탭 목록·접속 메시지에 함께 표시됩니다. 설정 파일이나 JSON 데이터를 직접 수정한 뒤에는 `/darkforest reload family`를 실행하세요.

## 접속 종료 아바타

등록된 플레이어가 나가면 인벤토리와 체력, 스킨 프로필을 저장하고 같은 스킨의 네이티브 Mannequin 엔티티를 남깁니다. `avatar.yml`의 `avatar.pose`로 `SLEEPING` 등 마네킹 자세를 설정할 수 있으며, Discord 인증을 사용하지 않는 서버는 `registered-only: false`로 설정할 수 있습니다.

- 주인이 다시 접속하면 아바타가 제거되고 저장된 상태가 복구됩니다. 서버 재시작 후에도 저장 데이터로 아바타를 복구합니다.
- 아바타는 공격받아 죽을 수 있으며, `death.kill-on-join`이 켜져 있으면 주인은 다음 접속 때 사망 처리됩니다. 드롭 위치와 `keepInventory` 게임 규칙 적용 여부도 `death`에서 설정합니다.
- 우클릭 GUI는 기본 45칸입니다. 1번 칸은 주인의 머리, 3~6번은 방어구, 8번은 왼손, 9~35번은 인벤토리, 36~44번은 핫바입니다. 아이템 복제 방지를 위해 일부 대량 이동 조작은 막힙니다.
- `gui.restrict-armor-slot`은 방어구 위치를 제한하고, `gui.binding-curse`는 귀속 저주 아이템을 잠급니다. `hitbox` 설정으로 누운 자세에서 공격 판정을 보조할 수 있습니다.
- 청크를 계속 유지하는 `keep-chunk-loaded: true`는 인원이 많은 서버에서 부하를 높일 수 있습니다. 운영 상황에 맞게 조정하세요.

아바타 설정은 `avatar.yml`, 저장 경로는 `plugins/Darkforest/info/avatars/<uuid>.json`입니다. 이 파일에는 오프라인 중인 플레이어 인벤토리 원본이 있으므로 임의로 지우거나 편집하지 마세요. 데이터가 손상된 경우 해당 플레이어의 접속이 차단될 수 있으며, 복구 후 `/darkforest reload avatar`를 실행합니다. 플러그인을 제거하기 전에 각 아바타 주인이 한 번 접속해 저장 상태를 복구하도록 하세요.

## 설정 파일 전체 목록

설정 파일은 주석을 포함한 기본 예제로 제공됩니다. 주석(`#`)은 설명일 뿐 YAML 값으로 읽히지 않으므로 필요한 값만 수정하고 주석은 자유롭게 유지하거나 보강할 수 있습니다.

| 서버 파일 | 조정 대상 |
|---|---|
| `config.yml` | 강화·랜덤 인챈트 전체 사용 여부와 디버그 로그 |
| `world.yml` | 월드 경계 크기·중심 좌표와 나침반 목표 좌표 |
| `registry.yml` | 강화 능력치·특수 능력·비용 타입 등록 및 활성화 |
| `enhance/logging.yml` | 강화 결과 로그 저장·순환 |
| `end.yml` | 엔드 일정·드래곤·폐쇄·엔드시티·구조물 전리품 및 관련 메시지 |
| `nether.yml` | 네더 화염과 워든 드롭 |
| `auth.yml` | Discord 인증·봇·명령·메시지 설정 |
| `family.yml` | 가문 기능·접속 제한·네더·스킨·Discord 공간 설정 |
| `evaluation.yml` | 유저 평가 채널·항목·메시지 설정 |
| `avatar.yml` | 접속 종료 아바타와 인벤토리 GUI 설정 |
| `gamerules.yml` | 게임룰 적용과 탭 목록 핑 표시 |
| `feedback.yml` | 공용 파티클 활성화·표시 위치, 아이템 hover 및 공용 소리 |
| `items.yml` | 사용자 정의 아이템과 강화 장비 그룹 정의 |
| `costs.yml` | 강화 및 인챈트 비용·증가 규칙, 환급·보호 설정, 공용 비용 표시 형식 |
| `enhance/enhance.yml` | 강화 최대 단계·확률·월드 제한·능력치 안전망·최대 단계 연출 |
| `enhance/presentation.yml` | 강화 단계 표시, 아이템 lore, 미리보기 |
| `enhance/gui.yml` | 강화 GUI 레이아웃과 버튼 |
| `enhance/feedback.yml` | 강화 결과 메시지·사운드·파티클 |
| `enchant/enchant.yml` | 랜덤 인챈트 후보·가중치·레벨·슬롯·저주·고정 기능 |
| `enchant/display.yml` | 인챈트 표시와 아이템 lore |
| `enchant/gui.yml` | 인챈트·고정 GUI 레이아웃 |
| `enchant/feedback.yml` | 인챈트 결과 메시지·사운드·파티클 |
| `enhance/attributes/*.yml` (7개) | `attack-speed`, `damage-boost`, `mining-efficiency`, `projectile-count`, `max-health`, `armor`, `move-speed` 능력치와 그룹별 값 |
| `enhance/skills/*.yml` (14개) | `invulnerability-ignore`, `shield-delete`, `shield-break`, `armor-ignore`, `stun`, `double-drop`, `auto-pickup`, `thunder-strike`, `damage-immunity`, `damage-reduction`, `thorns`, `double-jump`, `unbreakable`, `life-steal` |
| `pack.yml` | 리소스팩 생성 형식, 원본 에셋 변환, zip 출력, 플레이어 전송 및 내장 호스팅 |
| `plugin.yml` | 플러그인 메타데이터, 루트 명령어·별칭·기본 권한 (서버 설정용이 아님) |

강화와 인챈트 비용은 하나의 `costs.yml`에서 관리하며, 커스텀 아이템은 `items.yml`에서 정의해 두 기능과 전리품에서 공용으로 참조합니다. 구버전 설정을 새 구조로 자동 이관하거나 병합하지 않으므로, 필요한 값은 업데이트 전에 해당 기능별 파일로 직접 옮기세요.

`plugins/Darkforest/`의 `data.yml`, `info/`, `enhance/enhance-log.txt`, `pack/build/`, `pack/registry.yml`은 실행 중 생성·갱신되는 데이터입니다. `data.yml`에는 드래곤 처치에 따른 엔드 폐쇄 상태가, `info/`에는 인증 및 아바타 저장 데이터가 들어갑니다. `pack/registry.yml`은 글리프 코드포인트 배정 기록이므로 직접 삭제하지 마세요.

### 기본값 빠른 참조

아래 값은 JAR에 포함된 기본 YAML 템플릿 기준입니다. 서버의 YAML에서 키를 생략하면 이 기본값이 적용됩니다. 강화 단계별 효과를 자세히 바꾸려면 `enhance/attributes/`와 `enhance/skills/`의 실제 파일을 기준으로 조정하세요.

| 파일/기능 | 기본 동작 |
|---|---|
| `config.yml` | `enhance.enabled: true`, `enchant.enabled: true`, `debug: false`만 관리합니다. |
| `end.yml` | 엔드는 서울 시간 매일 09:00부터 2시간 열리고, 드래곤 체력은 400·근접 피해는 15입니다. |
| `auth.yml` | Discord 인증 활성화, OP 우회 비활성화, `userName` 사용 및 게임 표시명·Discord 닉네임 변경 활성화입니다. |
| `avatar.yml` | 아바타 활성화, 등록자만 생성, 청크 유지 활성화입니다. |
| `gamerules.yml` | `keep-inventory`와 팬텀 소환은 꺼지고 탭 핑 표시는 켜져 있습니다. |
| `feedback.yml` | 공용 파티클은 꺼지고 아이템 hover와 선택 클릭 소리는 켜져 있습니다. |
| `enhance/enhance.yml` | 최대 10강, `on-fail` 확률 모드, 안전망 검사는 20틱마다입니다. 1~5강 성공 확률은 100/90/80/70/60%, 6~10강은 50%입니다. |
| `items.yml` | 검·창·도끼·도구·활/쇠뇌·방어구·겉날개·말/앵무조개 갑옷 등 17개 강화 그룹과 마법가루·강화석·보호석 정의입니다. |
| `costs.yml` | 강화 시도는 강화석 1개, 환급률은 0%, 보호 기능은 꺼져 있습니다. 인챈트 굴리기와 고정은 마법가루를 사용하며 고정 비용은 횟수마다 2배, 고정 해제는 비활성화입니다. |
| `enchant/enchant.yml` | 책을 제외한 모든 재료가 대상, 슬롯은 1개에서 최대 8개, 저주별 확률은 0.1%, 일반 인챈트 가중치는 동일하고 레벨은 균등 무작위입니다. |
| `pack.yml` | 리소스팩 생성과 시작/리로드 시 빌드는 켜짐. `mcmeta` 포맷 기본 범위는 선택된 Paper 버전의 adapter가 정하며, 접속 시 자동 전송과 내장 HTTP 호스팅은 꺼져 있습니다. |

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
- `/darkforest reload` 또는 `/darkforest reload all`: 공용 피드백·비용·아이템과 강화, 랜덤 인챈트, 리소스팩, 엔드/네더, 인증, 아바타, 게임룰 설정을 다시 읽습니다.
- `/darkforest reload enhance`: 강화 설정, 아이템 그룹, 효과, 비용을 다시 읽습니다.
- `/darkforest reload enchant`: 랜덤 인챈트 설정과 활성 아이템 상태를 다시 읽습니다.
- `/darkforest reload pack`: 리소스팩 설정을 다시 읽습니다.
- `/darkforest reload end`: `end.yml`과 `nether.yml` 설정을 다시 읽고 관련 반복 작업을 재시작합니다.
- `/darkforest reload auth`: 인증 설정과 등록 파일을 다시 읽고 디스코드 봇을 재시작합니다.
- `/darkforest reload avatar`: `avatar.yml` 설정을 다시 읽고 아바타를 다시 소환합니다.
- `/darkforest reload gamerule`: `gamerules.yml`을 다시 읽고 설정한 게임룰을 적용합니다.
- `enhance/enhance.yml`의 `stats.tick-interval`은 외부 플러그인이 직접 바꾼 장비 상태를 찾는 안전망 주기입니다. 일반 장비 변경은 이벤트 후 다음 틱에 반영되며 `/darkforest reload enhance` 후 주기 변경도 적용됩니다.
- 기능별 설정 파일은 누락 시 JAR의 기본 파일로 생성됩니다. 구 설정 파일과 사용자 데이터는 자동 이관되지 않으므로, 필요한 값을 직접 옮기고 기존 파일은 백업 후 수동으로 정리하세요.
- `enhance/logging.yml`의 `logging.enhance-results`를 켜면 `logging.max-size-mb`(기본 10MB)와 `logging.max-files`(기본 5개)에 따라 강화 기록이 회전합니다. `pack.yml host`는 공개 HTTP 포트를 열므로 방화벽에서 필요한 포트만 허용하고 `max-pack-size-mb`를 서버 리소스에 맞춰 설정하세요.
- `plugin.yml`의 명령어/권한 변경은 플러그인 재빌드와 서버 재시작이 필요합니다.

### YAML 작성 규칙
- 들여쓰기는 공백을 사용하고 같은 계층의 들여쓰기 폭을 일관되게 유지합니다. 탭 문자로 들여쓰지 마세요.
- 시간은 `1d2h30m10s` 형식이며, 숫자만 쓰면 초입니다. 시각과 날짜는 YAML이 숫자로 오해하지 않도록 따옴표로 감싸세요. 예: `"19:00:00"`, `"2026-12-25 20:00:00"`.
- 플레이어에게 표시되는 대부분의 문구는 MiniMessage를 사용합니다. 예: `"<gold>강화 성공</gold>"`; 꺾쇠 괄호를 일반 문자로 표시하려면 MiniMessage escaping 규칙을 따르세요.
- 아이템 재료명은 Bukkit `Material` 이름(예: `DIAMOND_SWORD`), 그룹명은 `items.yml`의 `groups` 키를 사용합니다. 그룹 키를 상세 효과/비용 YAML에서 잘못 쓰면 효과가 적용되지 않거나 로그 경고가 발생할 수 있습니다.
- 숫자 확률은 퍼센트 단위로 적고, 효과별 `levels`를 지정하면 `total` 기반 직선 증가보다 단계별 값이 우선합니다.

## 운영자 설정 가이드

### 강화 대상·단계·확률
`items.yml`의 `groups` 키(예: `sword`)는 다른 효과 YAML의 `targets`와 `costs.yml`의 `enhance.costs.groups`에서 공통으로 참조합니다. `match`는 재료명 패턴이며 `*`는 임의 문자열, `exclude`는 그룹에서 제외할 패턴입니다. 예를 들어 `"*_SWORD"`는 모든 검, `"WOODEN_*"`은 나무 도구입니다. 특정 그룹에서만 최대 단계를 바꾸거나 확률을 다르게 하려면 해당 그룹에 `max-level`과 `chances`를 지정합니다.

`enhance/enhance.yml`의 `chances` 키는 시도 후 도달할 목표 강화 단계입니다. `"7"`은 6강에서 7강으로 시도하는 확률이며 `"1-5"`처럼 구간을 쓸 수 있습니다.

| `chance-mode` | 의미 |
|---|---|
| `on-fail` | `success`는 전체 시도의 성공률입니다. 실패한 시도 중 `destroy` 비율로 파괴되고, 파괴되지 않은 나머지 실패 중 `down` 비율로 하락하며 나머지는 단계가 유지됩니다. |
| `absolute` | `success`, `down`, `destroy`는 모두 전체 시도 중 각각의 확률이며, 남는 확률은 단계 유지 실패입니다. |

그룹별 확률 값은 기본 `enhance.yml` 확률을 덮어씁니다. 확률 합계가 의도와 다르게 보이지 않도록 `/darkforest enhance info`와 GUI 미리보기로 실제 적용 값을 확인하세요.

### 능력치와 특수 능력
효과 YAML의 `targets` 아래에서 `items.yml`의 `groups`에 정의한 그룹을 지정합니다. 공통 필드는 다음과 같습니다.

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

능력치의 `mode`는 `percent`(기본 attribute 값에 비례해 증가) 또는 `flat`(수치를 그대로 더함)입니다. 특수 효과별 추가 키와 적용 방식을 포함한 예제는 각각의 `enhance/attributes/*.yml` 및 `enhance/skills/*.yml` 주석을 참고하세요. `registry.yml`의 `registry.stats`, `registry.skills`에서 ID별로 효과를 끌 수 있습니다.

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
`costs.yml`의 내장 비용 타입은 `item`, `exp-level`, `exp-points`, `food`, `health`, `money`입니다. `money`는 Vault 경제 연동이 있어야 실제 사용할 수 있습니다. `items.yml`의 `custom:` 아래 커스텀 아이템을 정의한 뒤 `costs.yml`에서 ID를 참조하고, `/darkforest enhance give <플레이어> <id> [수량]`으로 지급할 수 있습니다.

비용 단계 키는 목표 강화 단계이며, 항목이 없으면 비용이 없습니다. `default`에 전역 비용을 넣고 `groups` 아래 그룹별 비용으로 덮어쓸 수 있습니다. `refund`는 결과별 환급률(0~100%)입니다. `protections`는 파괴/하락 결과 때 보호 아이템을 소모해 결과를 단계 유지 실패로 바꿉니다. 해당 기능의 재료 비교 기준(`match`), 적용 단계(`levels`), 그룹(`groups`)을 주석과 함께 조정하세요.

### 아이템 lore와 GUI
`enhance/enhance.yml`의 `display`는 강화 단계 표기를 별 또는 숫자로 정하고, `lore.layout`은 아이템 lore에 붙는 블록의 순서를 정합니다. `lore.stats.mode`는 `custom`(사용자 템플릿) 또는 `minecraft`(바닐라 속성 툴팁 형태)입니다. `minecraft` 모드는 실제 능력치가 없는 투사체 수 같은 값도 `extra-lines`로 보일 수 있습니다. `lore.enabled: false`이면 단계 표기만 남기고 능력치/특수 능력 lore를 끕니다.

효과 줄 템플릿에서 자주 쓰는 값은 `<name>`, `<value>`, `<unit>`, `<level>`, `<max>`, `<req>`, `<group>`, `<id>`입니다. 그룹별 추가 단순 설정값도 `<ticks>`처럼 사용할 수 있습니다. 숫자 서식은 `<value:1:sign>`(소수 1자리, 양수에 `+`) 및 `<value:int>` 등을, 계산식은 `<math:'duration_ticks/20':1>` 형태를 사용합니다. 계산식은 `+ - * / % ( )`, `min`, `max`, `pow`, `floor`, `ceil`, `round`, `abs`를 지원합니다.

GUI의 `rows`는 1~6, `target-slot`과 각 GUI 아이템 `slot`은 0부터 시작하는 슬롯 번호입니다. `filler`, `target-empty`, `info`, `anvil`, `decorations`의 재료·이름·lore·툴팁을 바꿀 수 있습니다. 배경 GUI는 `pack/ui/enhance/<이름>.png` 에셋과 리소스팩이 필요합니다.

강화 GUI에서 클릭과 드래그는 모두 취소되며, 아이템 이동·shift-click·핫바 스왑으로 강화 재료를 복제하거나 빼낼 수 없습니다. `EnhanceEvent`는 비용 차감 전에 발생하므로 취소하면 비용과 아이템이 바뀌지 않습니다. 시도 처리는 동기 이벤트 안에서 끝나고 GUI를 닫아도 작업이 중간에 남지 않지만, 프로세스 강제 종료나 디스크 손상까지 비용·인벤토리 저장의 원자성을 보장하는 트랜잭션은 아닙니다. `EnhancedEvent`는 결과 반영 이후 발행되며 취소용 이벤트가 아닙니다.

### 엔드·네더·리소스팩
- `end.yml`의 엔드 스케줄은 `FIXED`, `DAILY`, `WEEKLY`, `MONTHLY`를 지원합니다. 하나라도 현재 열려 있는 스케줄이 있으면 엔드가 열립니다. `end-access.enabled: false` 또는 유효 스케줄이 없으면 일정 제한 없이 열립니다. 단, 드래곤 처치로 저장된 폐쇄 상태는 별도이며 `/darkforest end reopen`으로 해제해야 합니다. 시간대는 `timezone`으로 지정합니다.
- `end.yml`의 `dragon`에서 체력, 근접 공격 피해, 브레스, 번개·졸개·포효·운석 스킬을 조정하고, `end-close`에서 드래곤 처치 후 엔드 폐쇄 시점을 설정합니다. `end-city`와 전리품도 이 파일에서, `nether-fire`와 `warden-drop`은 `nether.yml`에서 관리합니다.
- 리소스팩 원본은 `plugins/Darkforest/pack/`에 둡니다. 경로 첫 폴더가 `pack.yml`의 `types` 키와 연결됩니다. 예: `pack/ui/enhance/classic.png` → `type: ui`, `path: enhance/classic`.
- `/darkforest pack sample`로 예제 에셋을 만들고, `/darkforest pack build`로 zip을 생성합니다. 플레이어에게 보내려면 외부 URL을 설정하거나 `pack.yml`의 내장 `host`를 켜고, `send.enabled`로 자동 전송을 설정합니다. 내장 서버는 설정된 ZIP 파일 하나의 정확한 파일명 경로만 `GET`/`HEAD`로 제공하고, 요청 대기열·동시 작업 수·최대 파일 크기를 제한하며 SHA-1/ETag 응답 헤더를 보냅니다. 인증/TLS 기능은 없으므로 인터넷에 공개하는 경우 전용 포트만 방화벽에서 허용하고 공개 URL·용량 제한을 확인하세요.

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
| `/darkforest enhance open` | `darkforest.use` | 플레이어가 강화 GUI를 엽니다. |
| `/darkforest enhance give <플레이어> <id> [수량]` | `darkforest.admin` | 커스텀 강화 재료를 지급합니다. |
| `/darkforest enhance refresh`, `setlevel`, `info`, `settings` | `darkforest.admin` | 손에 든 아이템 lore 갱신, 강화 단계 설정, 적용 능력치와 다음 확률 확인, 지원 설정 조회·변경. |
| `/darkforest enchant ...` | 하위 명령에 따라 다름 | [랜덤 인챈트](#랜덤-인챈트-시스템) GUI 및 관리 명령입니다. |
| `/darkforest end [status\|reopen\|settings]` | `reopen`은 `darkforest.end.admin`, `status`는 전체 | 엔드 상태 확인, 드래곤 처치 후 폐쇄 해제, 엔드 설정 관리. |
| `/darkforest pack <build\|info\|glyphs\|sample\|send\|settings>` | `darkforest.admin` | 리소스팩 생성·정보·글리프·예제·전송 및 지원 설정 관리. |
| `/darkforest auth <register\|delete\|block\|unblock\|stop\|start\|list\|info>` | `darkforest.admin` | [디스코드 인증](#디스코드-인증) 관리. |
| `/darkforest reload [all\|enhance\|enchant\|pack\|end\|auth\|avatar\|gamerule]` | `darkforest.admin` | 설정을 다시 읽습니다. 인수를 생략하면 전체 리로드입니다. |

Paper에 등록된 루트 명령은 `/darkforest`이며 `/df`만 별칭으로 제공합니다. `/game`·`/gm`은 다른 플러그인과의 충돌을 줄이기 위해 제거했습니다. `/end`·`/ee`·`/ender` 독립 명령은 등록되어 있지 않습니다. 대부분의 명령은 탭 완성을 지원합니다. 엔드 관리·우회 권한은 `darkforest.end.admin`·`darkforest.end.bypass`이며, 기존 `enderedit.admin`·`enderedit.bypass`도 하위 호환을 위해 유지하고 deprecated로 표시했습니다.

## 확장 API

애드온은 공개 확장 계약과 기능 API를 제공하는 `darkforest-api`만 Darkforest 의존성으로 사용하면 됩니다. API artifact는 `darkforest-core`에 의존하지 않으며, Paper 기능 adapter의 계약은 API의 `enchant`, `item`, `avatar`, `text`, `registry`, `attribute`, `pack`, `nametag` 패키지에 있고 구현은 통합 플러그인 JAR에 포함됩니다. 런타임 구현은 플러그인 시작 시 Bukkit `ServicesManager`에 등록됩니다.

`io.github.lumpq.darkforest.api.DarkforestApi.find()`는 `Optional<DarkforestApi>`를 반환합니다. 애드온은 `enhance()`와 `enchant()`로 기능에 접근하며, 강화 타입과 정적 편의 API는 `io.github.lumpq.darkforest.enhance.api` 패키지의 `Enhance*` 이름을 사용합니다. 정적 편의 API는 `EnhanceApi`입니다. API와 core 클래스를 애드온 JAR에 포함하지 말고, `plugin.yml`에 `depend: [Darkforest]`를 선언하세요.

API의 Bukkit/Paper 타입은 서버가 제공하므로 애드온 JAR에 API/core를 shade하지 마세요. standalone API에 없는 core 내부 구현 helper는 아래 공개 API 예제에서 사용하지 않습니다.

### Maven Central에서 API 사용하기

API 릴리스는 Maven Central의 `io.github.snow1026:darkforest-api` 좌표로 게시하도록 설정되어 있습니다. 저장소의 기본 버전은 `1.0.0-SNAPSHOT`이며 SNAPSHOT은 Central에 게시할 수 없으므로, 실제로 게시된 release 버전을 확인해 사용하세요. 외부 애드온은 다음처럼 Central과 API를 선언하고, 서버에는 통합 Darkforest 플러그인 JAR을 별도로 설치합니다.

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    compileOnly("io.github.snow1026:darkforest-api:<published-version>")
}
```

API의 공개 시그니처는 Bukkit/Paper 타입을 사용합니다. 애드온 프로젝트에 대상 서버 API가 아직 compile classpath로 제공되지 않는 경우에는 Paper 저장소와 대상 서버 버전에 맞는 `paper-api` `compileOnly` 의존성을 추가해야 합니다. 이는 Darkforest 모듈 의존성이 아니라 플러그인이 컴파일할 서버 API입니다. API 및 core 클래스를 애드온 JAR에 포함하지 마세요.

GitHub Release를 `v1.0.0`처럼 발행하면 배포 workflow가 플러그인 JAR과 독립 API JAR을 Release 자산으로 올립니다. 별도 `Publish API` workflow는 `v` 접두사를 제거한 버전으로 API를 Maven Central에 게시합니다. Central Portal에서 `io.github.snow1026` namespace를 등록·검증하고 저장소 secrets `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `SIGNING_IN_MEMORY_KEY`, `SIGNING_IN_MEMORY_KEY_ID`, `SIGNING_IN_MEMORY_KEY_PASSWORD`를 설정해야 합니다. 사용자명/비밀번호는 Central Portal에서 발급한 user token이며, GPG 공개키는 공개 keyserver에 올려야 합니다. 비밀 값은 저장소 파일에 넣지 마세요. Java package 경로는 기존 애드온 호환성을 위해 `io.github.lumpq`로 유지하며, Maven group ID와 Java package 경로는 서로 달라도 됩니다.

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
        int level = api.enhance().level(item);
    }
}
```

### 공개 API 요약
- 강화: `api.enhance().isActive()`, `isEnhanceable(item)`, `level(item)`, `maxLevel(item)`, `setLevel(item, level)`, `refreshLore(item)` 또는 정적 `EnhanceApi` 편의 메서드.
- 랜덤 인챈트: `api.enchant()`로 활성 상태, 대상 여부, 슬롯·굴림·고정 목록을 조회하고, 슬롯 변경/굴림/고정·해제/초기화를 수행할 수 있습니다.
- 굴림 결과는 API 소유 DTO(`DarkforestApi.RollResult`, `AppliedEnchantment`)로 반환되어 core 구현 클래스를 노출하지 않습니다.

### 랜덤 인챈트 API

`DarkforestApi`는 인챈트 기능 활성화 상태, 아이템 대상 여부, 슬롯·굴림 횟수·고정 목록 조회와 슬롯 설정, 인챈트 고정/해제/초기화 및 lore 갱신을 제공합니다. `api.enchant().roll(item)`은 아이템을 직접 변경하지만 비용을 차감하지 않으므로, 플레이어에게 일반 굴리기를 제공할 때는 GUI 흐름이나 비용 처리를 별도로 고려해야 합니다.

GUI에서 굴리거나 고정/해제할 때는 플러그인의 비용 처리와 이벤트 흐름이 적용됩니다. API를 통한 직접 조작은 비용을 차감하지 않으므로 필요한 검증·처리를 애드온에서 별도로 수행하세요.

### 애드온 확장 계약

`darkforest-api`에는 `EnhanceStat`, `EnhanceSkill`, `EnhanceEffect` 및 관련 모델, `CostType`/`CostEntry` 계약, lore 확장점, Enhance/Enchant 이벤트가 들어 있습니다. 강화 API 타입과 이벤트는 모두 `enhance.api` 하위 패키지에서 `Enhance*` 이름을 사용합니다. Bukkit `Listener`를 구현한 효과는 등록 시 리스너도 연결되고 소유 애드온이 비활성화되면 등록이 해제됩니다. `AttributeStat` 편의 구현은 현재 `darkforest-core`에만 있으므로 standalone API 사용 예제로는 취급하지 않습니다.

### 사용자 정의 일반 능력치

바닐라 `Attribute`로 표현할 수 없는 효과는 `EnhanceStat`을 상속해 구현합니다. `bucket(binding)`이 null이 아닌 값이면 장착 중인 아이템들의 `Active.value()`를 버킷별로 합산해 `apply(entity, totals)`에 전달합니다. 이벤트 기반 능력치는 `bucket`에서 null을 반환하고 이벤트 핸들러에서 `activeOn(entity)`로 활성 효과를 조회하면 됩니다. 클래스가 Bukkit `Listener`를 구현하면 `registerStat`이 리스너 등록도 처리합니다.

```java
package example.addon;

import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.Binding;
import io.github.lumpq.darkforest.enhance.api.EnhanceApi;
import io.github.lumpq.darkforest.enhance.api.EnhanceStat;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExampleAddon extends JavaPlugin {
    @Override
    public void onEnable() {
        EnhanceApi.registerStat(new DamageReductionStat(this));
    }

    public static final class DamageReductionStat extends EnhanceStat implements Listener {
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

이 능력치의 설정은 애드온 JAR의 `src/main/resources/enhance/attributes/addon-damage-reduction.yml`에 둡니다. 여기서는 흉갑 그룹에서 최대 강화 시 피해를 15% 줄이는 예입니다.

```yaml
lore:
  name: "피해 감소"
  unit: "%"
targets:
  chestplate:
    level: max
    total: 15
```

직접 구현한 능력치도 기본 능력치와 똑같이 `registry.yml`의 `registry.stats.addon-damage-reduction`으로 켜고 끌 수 있으며, `enhance/presentation.yml`의 능력치 로어 순서·표시 설정을 따릅니다. 단계별 값은 `targets`의 `total` 또는 `levels`로 설정하고, `Active`에서 단계별 계산값과 `Binding` 설정을 읽을 수 있습니다. 애드온이 비활성화되면 등록한 핸들러와 효과는 자동 해제됩니다.

### 사용자 정의 특수 능력

특수 능력은 `EnhanceSkill`을 상속하며 필요하면 Bukkit `Listener`를 함께 구현합니다. `EnhanceApi.registerSkill`은 객체가 `Listener`일 때 이벤트 리스너도 등록합니다. `mainHand(entity)`로 주 손의 활성 효과를 확인할 수 있고, 투사체 기반 효과는 `projectile(projectile)`로 발사 시점에 기록된 강화 정보를 조회합니다.

```java
import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.Plugin;

public final class ExampleSkill extends EnhanceSkill implements Listener {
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

이 클래스는 애드온의 `onEnable()`에서 `EnhanceApi.registerSkill(new ExampleSkill(this))`로 등록하고, `src/main/resources/enhance/skills/addon-example.yml`에 대상 그룹/해금 단계/설정값을 둡니다. `EnhanceEffect`를 직접 상속하기보다 `EnhanceStat` 또는 `EnhanceSkill`을 사용하세요. 효과별 `targets.<그룹>`의 숫자·문자열·불리언 값은 `Active`의 `binding().params()`와 lore 치환자에서 접근할 수 있으며, `parseSettings`를 구현하면 사용자 정의 설정 객체를 `Active.settings(...)`로 전달할 수 있습니다.

### 비용 타입과 이벤트
- 사용자 비용 타입은 `CostType`을 구현해 `id()`, `owner()`, `parse(ConfigurationSection, CostItems)`를 제공하고 `EnhanceApi.registerCostType(...)`로 등록합니다. 이 비용 등록소는 강화와 랜덤 인챈트가 공유합니다. 반환하는 `CostEntry`는 표시명/수량, 보유 확인(`has`), 차감(`take`), 보유량 표시(`haveText`), 선택적 환급(`refund`)을 구현합니다. YAML에서는 `type: <등록한 id>`를 사용합니다.
- 강화 시도 전에는 `EnhanceEvent`에서 `getPlayer()`, `getItem()`, `getRule()`, `getLevel()`, `getTarget()`, `getChance()`를 읽고 `setCancelled(...)`, `setCancelMessage(...)`, `setChance(...)`를 사용할 수 있습니다. 아이템은 복사본으로 제공됩니다.
- 강화 직후 `EnhancedEvent`는 `getFromLevel()`, `getToLevel()`, `getResult()`, `isProtectedUsed()`를 제공합니다. 결과 종류는 API의 `EnhanceResult` (`SUCCESS`, `FAIL`, `DOWN`, `DESTROY`)입니다.

## 모듈 및 Paper 버전 설계

모듈 의존 방향은 `darkforest-api`를 독립 계약으로 두고 core, mappings, plugin이 이를 참조합니다. Paper만 지원하며, 각 버전 mappings는 자체 `paperDevBundle`로 NMS를 컴파일합니다.

| 모듈 | 역할 |
|---|---|
| `darkforest-api` | core에 의존하지 않는 Enhance/Enchant 공개 계약·이벤트·비용 계약과 도메인별 adapter SPI, 버전 descriptor 기반 `PaperAdapterRegistry`를 제공합니다. |
| `darkforest-core` | 게임 기능 및 Enhance/Enchant 엔진 구현. 수식·비용 계산도 core 안에 포함하며, Paper API 접근은 API adapter facade를 사용합니다. 기본 컴파일 API는 Paper 26.3입니다. |
| `mappings` | Paper 1.21.9 API를 최저 공통 기준으로 삼는 `enchant`, `registry`, `item`, `avatar`, `text`, `attribute`, `pack`, `nametag` 구현과 공통 패킷 처리를 보관합니다. |
| `mappings:v1_21_9` … `mappings:v26_4` | 각 Paper 개발 번들로 컴파일한 NMS adapter와 `META-INF/darkforest/adapters/<version>.properties` descriptor를 제공합니다. API 차이가 발견되면 해당 버전 구현에서 override하고, 이름표 구현 클래스명은 `PaperNameTagAdapter`로 통일합니다. |
| `darkforest-plugin` | bootstrap·기본 리소스·필요한 라이브러리와 8개 mappings output을 단일 JAR로 조립합니다. 기본 개발 서버 버전은 Paper 26.3입니다. |

지원 서버는 Paper뿐이며 Spigot과 Folia는 지원하지 않습니다. Paper 26.1 개발 번들이 없어 `mappings:v26_1`은 게시된 26.1.1 Paper 개발 번들을 사용합니다. 공통 adapter는 최저 지원 API로 컴파일하고 버전 고유 NMS/API 차이는 각 `mappings:v*` 모듈에서 처리합니다. 시작 시 `Bukkit.getMinecraftVersion()`으로 descriptor를 선택하고 모든 도메인 adapter의 버전 일치를 검사합니다. 각 버전 모듈의 `PaperNameTagAdapter`가 NMS 채널과 패킷 타입을 처리하며, 패킷 재작성 내부의 reflection은 nametag 구현에 한정됩니다. Smoke workflow는 8개 지원 Paper 버전에서 서버 시작, 플러그인 활성화, API 서비스 등록 및 provider 선택을 확인합니다.

모든 지원 Paper 버전은 같은 통합 JAR을 사용하며 아바타는 네이티브 Mannequin 엔티티를 사용합니다. `avatar.pose` 값은 마네킹 자세에 적용됩니다. 스케줄링은 Paper의 Bukkit scheduler를 사용하며 공유 아바타 GUI는 동시 편집을 방지하기 위해 한 명만 열 수 있습니다.

Smoke workflow는 서버 기동과 plugin/provider 등록까지만 검사하며, 로그인·전투·GUI 및 실제 패킷 렌더링은 검증하지 않습니다. 운영 배포 전에는 대상 서버에서 애드온 및 Adventure 런타임 동작을 추가 확인하세요.

## 코드 구성

| 소스 경로 | 책임 |
|---|---|
| `darkforest-core/src/main/java/io/github/lumpq/darkforest/Darkforest.java` | 플러그인 시작/종료, 내장 효과 등록, 리스너·반복 작업·명령어 초기화 |
| `darkforest-api/src/main/java/io/github/lumpq/darkforest/enhance/api/`, `.../enchant/api/`, `.../common/cost/` | `EnhanceApi` 진입점과 강화 확장 계약, 인챈트 API, 비용 인터페이스 |
| `darkforest-api/src/main/java/io/github/lumpq/darkforest/<domain>/adapter/` | 인챈트·registry·아이템·아바타·텍스트·attribute·pack·nametag의 공개 adapter 계약 |
| `darkforest-plugin/src/main/java/io/github/lumpq/darkforest/integration/DarkforestApiProvider.java` | 공개 API 호출을 core 엔진으로 연결 |
| `mappings/src/main/java/io/github/lumpq/darkforest/mappings/<domain>/` | Paper 1.21.9 기준 공통 구현과 도메인별 변환 |
| `mappings/v*/src/main/java/io/github/lumpq/darkforest/mappings/v*/` | 각 Paper 개발 번들 기준 NMS 및 필요한 API 차이 adapter (`PaperNameTagAdapter`) |
| `auth/` | Discord 봇(JDA), 계정 등록·저장, 접속 차단, 게임 내 이름 변경 및 매핑 어댑터 이름표 연결 |
| `avatar/` | 접속 종료 플레이어의 인벤토리·체력 저장, 마네킹 복구와 상호작용 GUI |
| `command/` | `/darkforest` 라우팅, 리로드 및 탭 완성 |
| `enchant/` | 랜덤 인챈트 엔진·슬롯·가중치·저주·비용, GUI와 명령어 구현 (공개 계약·이벤트는 `darkforest-api`) |
| `enhance/EnhanceRuntime.java`, `EnhanceConfig.java` | 강화 설정 로드, 단계/PDC, 확률 판정, 메시지·효과·로어 갱신 |
| `enhance/EnhanceGuiImpl.java`, `EnhanceCommandImpl.java` | 강화 GUI 이벤트와 명령 처리 |
| `enhance/api/` | 강화 엔진과 공개 API 연결, `AttributeStat` helper |
| `enhance/cost/` | 강화 비용 타입 구현, 비용 검사/차감/환급, 커스텀 아이템과 보호석 |
| `common/cost/` | 강화·랜덤 인챈트가 공유하는 비용 파서, 비용 타입 등록소와 비용 처리 (공개 계약은 `darkforest-api`) |
| `enhance/engine/` | 장비 능력치 주기 처리, 접속 시 처리, 투사체 강화 정보 기록 |
| `enhance/stat/`, `enhance/skill/` | 내장 능력치 7종과 특수 능력 구현 |
| `enhance/lore/` | MiniMessage lore 템플릿, 숫자/수식 파싱, 바닐라 속성 툴팁 및 GUI 미리보기 |
| `game/ender/` | 엔드 일정·출입·드래곤 처치/부활/스킬·관리 명령 |
| `game/nether/` | 시간 문자열 파싱과 네더 화염 규칙 |
| `pack/` | 이미지·아이템·사운드 에셋 변환, 글리프 관리, zip 생성·호스팅·전송 |
| `darkforest-plugin/src/main/resources/` | 사용자 기본 YAML, `plugin.yml`, 효과별 예제 설정 |
| `darkforest-core/src/test/` | JUnit 테스트 |

## 개발 및 검증

- Java toolchain은 API/core/plugin과 26.x mappings에서 JDK 25, 1.21.x mappings에서 JDK 24를 사용합니다. 빌드 환경에 두 JDK를 설치하세요. 서버 API와 Netty는 compile-only로 사용하며 서버가 런타임에 제공합니다.
- Java compile release는 21로 맞춰 1.21.x 서버에서 class-file 버전을 읽을 수 있게 합니다. Paper 26.x 실행에는 Java 25가 필요합니다.
- 테스트는 JUnit 5이며 `.\gradlew.bat test`로 실행합니다. 패키징은 `.\gradlew.bat build`이며, 서버 실행은 `.\gradlew.bat :darkforest-plugin:runServer`입니다.
- `.github/workflows/build-test.yml`은 pull request와 main push에서 전체 테스트 및 통합 JAR 빌드를 수행합니다.
- `.github/workflows/server-smoke.yml`은 요청된 8개 Paper 버전의 실제 서버를 matrix로 기동해 통합 JAR을 검증합니다.
- `.github/workflows/release-assets.yml`은 non-SNAPSHOT Release에 통합 플러그인 JAR과 독립 API JAR을 첨부합니다.
- `.github/workflows/publish-api.yml`은 독립 `darkforest-api` artifact만 GPG 서명해 Maven Central에 공개합니다. Release 태그의 `v` 접두사는 제거되어 Maven 버전이 되며, 수동 실행은 `version` 입력을 받습니다. 실제 게시에는 Central Portal namespace와 workflow secrets가 필요합니다.
- 남은 Paper API 직접 사용과 adapter 적용 범위는 `darkforest-core/VERSIONED_API_AUDIT.md`에 구분해 기록했습니다. adapter 계약은 API에, Paper 구현은 기능별 mappings 디렉터리에 둡니다.
- 변경 후 YAML 들여쓰기와 재료/그룹 ID를 확인하고 서버 로그에서 설정 파싱 경고를 살펴보세요. 운영 서버 설정을 바꾸기 전에 백업하고, 게임 내 `/darkforest enhance info`, `/darkforest end status`, `/darkforest pack info`로 반영 여부를 확인하세요.
