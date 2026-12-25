# Darkforest

장비 강화와 랜덤 인챈트, 가문끼리 파일런을 지키며 겨루는 팀 게임을 중심으로 엔드·네더 규칙, 디스코드 인증, 접속 종료 아바타를 더하는 생존 서버 플러그인입니다. [SnowLibrary](https://github.com/snow1026/SnowLib) 위에서 동작하며, JAR 하나로 **Paper, Spigot, Folia**를 모두 지원합니다.

| 강화 | 랜덤 인챈트 | 인챈트 고정 |
|---|---|---|
| ![강화 창](docs/images/enhance.png) | ![랜덤 인챈트 창](docs/images/enchant.png) | ![인챈트 고정 창](docs/images/lock.png) |

![강화석, 마법가루, 보호석과 버튼 텍스처](docs/images/items.png)

## 목차
- [요구 사항 및 설치](#요구-사항-및-설치)
- [플랫폼별 차이](#플랫폼별-차이)
- [텍스처와 리소스팩](#텍스처와-리소스팩)
- [명령어와 권한](#명령어와-권한)
- [디스코드 인증](#디스코드-인증)
- [가문 시스템](#가문-시스템)
- [팀 게임](#팀-게임)
- [파일런](#파일런)
- [접속 종료 아바타](#접속-종료-아바타)
- [설정 파일 전체 목록](#설정-파일-전체-목록)
- [운영자 설정 가이드](#운영자-설정-가이드)
- [랜덤 인챈트 시스템](#랜덤-인챈트-시스템)
- [확장 API](#확장-api)
- [모듈 구조](#모듈-구조)
- [개발 및 검증](#개발-및-검증)
- [배포](#배포)

## 요구 사항 및 설치

| 항목 | 조건 |
|---|---|
| 서버 | Minecraft 1.21.9 이상의 Paper, Spigot, Folia |
| Java | 1.21.x 서버는 21 이상, 26.x 서버는 25 이상 |
| 필수 플러그인 | [SnowLibrary 1.0.0](https://github.com/snow1026/SnowLib/releases) |
| 선택 플러그인 | Vault와 경제 플러그인 (`money` 비용을 쓸 때) |

1. `SnowLibrary-1.0.0.jar`와 `Darkforest-<버전>.jar`를 `plugins/`에 넣습니다.
2. 콘솔에서 관리자 계정을 먼저 등록하거나 인증을 끕니다. 아래 주의 사항을 확인하세요.
3. 서버를 시작하고 `/darkforest status`로 모듈별 시작 결과를 확인합니다.

> **처음 설치할 때:** `players.yml`의 `auth.enabled` 기본값은 `true`이고 `auth.bypass-ops`는 `false`라서 미등록 OP도 접속이 거부됩니다. 콘솔에서 `darkforest auth register <minecraftName> <userName>`로 관리자를 등록하세요. 가문 가입을 요구하는 `family.require-membership`도 기본으로 켜져 있습니다. 채팅도 기본으로 막혀 있습니다(`team.yml`의 `chat.mode`). 인증 없이 운영하려면 `auth.enabled: false`로 바꾸고 `darkforest reload auth`를 실행합니다.

처음 실행하면 기본 설정이 `plugins/Darkforest/`에 생성됩니다. 모든 파일은 SnowLib의 설정 API로 읽으며, 파일에 없는 키는 기본값으로 동작합니다.

### 이전 버전에서 업데이트

먼저 서버를 끄고 `plugins/Darkforest/`를 백업하세요. 사용자 데이터(`info/`, `family/`, `evaluation/`, `data.yml`)와 이미 지급한 강화석·마법가루는 그대로 쓸 수 있습니다.

- SnowLibrary가 필수가 되었습니다. 없으면 플러그인이 켜지지 않습니다.
- 리소스팩은 SnowLibrary가 만들고 보냅니다. `pack.yml`과 `plugins/Darkforest/pack/ui`, `icon`, `item` 폴더는 더 이상 읽지 않습니다. 직접 만든 이미지를 옮기는 방법은 [텍스처와 리소스팩](#텍스처와-리소스팩)을 참고하세요.
- 40여 개로 나뉘어 있던 설정은 [기능별 파일 9개](#설정-파일-전체-목록)로 합쳤습니다. 처음 시작할 때 예전 파일의 값과 주석을 새 파일로 자동으로 옮기고, 예전 파일은 `plugins/Darkforest/old-config/<시각>/`에 보관합니다. 문법이 잘못된 파일은 옮기지 않고 콘솔에 알립니다.
- `end.yml`의 `messages`는 `world.yml`의 `end-messages`로, `costs.yml`은 `items.yml`의 `costs`로, `feedback.yml`은 `config.yml`의 `feedback`으로 이름이 바뀌었습니다. 나머지 항목의 이름은 그대로입니다.
- `/darkforest enhance give`는 `/darkforest item give`로 바뀌었고, 창을 여는 `enhance open`, `enchant open`과 `darkforest.use` 권한은 없어졌습니다.
- 설정 파일에 이미 적힌 값은 바뀌지 않습니다. 최대 인원처럼 새 버전에서 기본값이 달라진 항목(`family.max-members`: 20 → 4)은 직접 바꾸세요.
- 새 창 모양을 쓰려면 `enhance.yml`의 `gui`와 `enchant.yml`의 `gui`, `lock-gui` 구역을 지우세요. 그대로 두면 예전 배치가 유지됩니다.
- 강화·인챈트 버튼에 장비 정보를 표시하려면 위 구역의 버튼 `lore`에 `<item>`(강화), `<enchants>`(인챈트)를 추가하세요.
- 강화석 등에 새 텍스처를 적용하려면 `items.yml`의 `pack:` 줄을 `texture: item/enhance_stone`, `item/enchant_dust`, `item/protect_stone`으로 바꾸세요. 새로 지급하는 아이템부터 적용되며, 예전 아이템과는 겹쳐 쌓이지 않습니다.
- API를 쓰는 애드온은 다시 빌드해야 합니다. [이전 API에서 옮기기](#이전-api에서-옮기기)를 참고하세요.

## 플랫폼별 차이

플랫폼은 시작할 때 SnowLib이 감지합니다. 강화, 랜덤 인챈트, 창, 텍스처, 엔드·네더 규칙, 디스코드 인증은 세 플랫폼에서 똑같이 동작합니다.

| 기능 | Paper | Folia | Spigot |
|---|---|---|---|
| 머리 위 이름표를 등록 이름으로 변경 | 지원 | 지원 | 미지원. 채팅과 탭 목록 이름만 바뀜 |
| 아이템·인챈트 이름을 플레이어 언어로 표시 | 지원 | 지원 | 한국어로 고정 |
| 채팅 속 아이템 위에 마우스를 올려 정보 보기 | 지원 | 지원 | 이름만 표시 |
| 가문별 네더 월드 | 지원 | 미지원. 공용 네더로 이동 | 지원 |
| 가문 리더 스킨 적용 | 지원 | 지원 | 미지원 |
| 아바타 데이터 이동 | Spigot 데이터를 읽을 수 있음 | Spigot 데이터를 읽을 수 있음 | Paper에서 저장한 데이터를 읽을 수 없음 |

지원하지 않는 기능은 경고를 남기고 건너뛰며 나머지는 계속 동작합니다. Folia에서는 아바타 인벤토리를 연 플레이어가 32블록보다 멀어지면 창이 닫힙니다.

이름표는 서버 내부 패킷을 바꾸므로 버전 모듈이 필요합니다. 1.21.9, 1.21.10, 1.21.11, 26.1.1, 26.1.2, 26.2, 26.3, 26.4용 모듈이 들어 있고, 맞는 모듈이 없는 버전에서는 이름표만 빠집니다.

## 텍스처와 리소스팩

강화 창과 인챈트 창의 배경, 버튼, 강화석, 마법가루, 보호석은 이 플러그인을 위해 새로 그린 텍스처입니다. SnowLibrary가 서버 버전에 맞는 리소스팩으로 만들어 플레이어에게 보내므로 따로 배포할 파일은 없습니다.

- 팩 생성과 전송은 `plugins/SnowLibrary/config.yml`의 `pack`에서 설정합니다. 기본 전송 방식은 HTTP 포트 `8163`을 사용하므로, 외부에서 접속하는 서버라면 이 포트를 열거나 SnowLibrary 문서에 따라 다른 방식을 고르세요.
- 전용 텍스처를 쓰지 않으려면 Darkforest `config.yml`에서 `textures.enabled: false`로 바꿉니다. 바닐라 아이템과 유리판으로 된 창이 표시됩니다.
- 팩을 받지 않은 플레이어에게는 바닐라 아이템으로 된 창을 자동으로 보여 줍니다. 다만 이미 지급한 강화석 같은 아이템은 팩이 없으면 누락된 텍스처로 보이므로, 팩 적용을 필수로 설정하는 것을 권장합니다.

### 텍스처 바꾸기

`plugins/Darkforest/pack/` 아래에 SnowLibrary와 같은 구조로 파일을 넣고 `/darkforest pack build`를 실행합니다.

| 파일 | 설정 |
|---|---|
| `pack/items/ruby.png` | `texture: ruby` (`items.yml`과 모든 창 버튼) |
| `pack/gui/forge.png` | `design.name: forge` (`enhance.yml`, `enchant.yml`) |

창 배경은 `design.rows`와 `gui.rows`가 같을 때만 사용합니다. 창 크기는 가로 176픽셀, 세로 `114 + 줄 수 × 18`픽셀입니다. 이름을 `이름공간:경로` 형식으로 적으면 다른 플러그인이 SnowLibrary에 등록한 텍스처도 쓸 수 있습니다.

## 명령어와 권한

기본 명령어는 `/darkforest`이고 별칭은 `/df`입니다. 아래에서 `df`는 둘 다 가능하며, 모든 명령은 자동 완성을 지원합니다.

| 명령어 | 권한 | 설명 |
|---|---|---|
| `df start`, `df stop` | `darkforest.admin` | [팀 게임](#팀-게임) 시작과 종료 |
| `df item give <플레이어> <아이템> [수량]` | `darkforest.admin` | `items.yml`의 커스텀 아이템 지급. `item take`는 회수, `item list`는 ID 목록 |
| `df pylon <list\|give\|remove\|settings>` | `darkforest.admin` | 파일런 목록, 지급, 바라보는 파일런 제거, 설정 변경 |
| `df item settings` | `darkforest.admin` | [금지 아이템과 토템](#금지-아이템과-불사의-토템) 설정 변경 |
| `df redeem` | 없음 (가문 리더) | [잃은 파일런을 다시 얻기](#파일런-재획득) |
| `df game settings` | `darkforest.admin` | 팀 게임과 가문의 주요 설정 변경 |
| `df status` | `darkforest.admin` | 모듈별 시작 결과 |
| `df reload [대상]` | `darkforest.admin` | 설정 다시 읽기. 대상: `all`, `item`, `enhance`, `enchant`, `end`, `auth`, `family`, `game`, `pylon`, `world`, `avatar`, `gamerule` |
| `df enhance info`, `setlevel <단계>`, `refresh`, `settings` | `darkforest.admin` | 손에 든 장비의 정보 확인, 단계 변경, lore 갱신, 주요 설정 변경 |
| `df enchant info` | 없음 | 손에 든 아이템의 슬롯과 고정 정보 |
| `df enchant roll`, `setslots <수>`, `lock <인챈트> [-p]`, `unlock <인챈트>`, `clear`, `settings` | `darkforest.admin` | 비용 없이 굴리기, 슬롯 변경, 고정(`-p`는 영구)과 해제, 초기화, 주요 설정 변경 |
| `df end status` | 없음 | 엔드 상태와 다음 개방 시각 |
| `df end open`, `reopen`, `settings` | `darkforest.end.admin` | 다음 정기 개방까지 열기, 드래곤 처치 폐쇄 해제, 설정 변경 |
| `df pack`, `pack build`, `pack send` | `darkforest.admin` | 텍스처 상태, 팩 다시 만들기, 팩 받기 |
| `df auth ...`, `df evaluation <start\|cancel>` | `darkforest.admin` | [디스코드 인증](#디스코드-인증)과 [유저 평가](#discord-유저-평가) |
| `df family ...` | `darkforest.admin` | [가문 시스템](#가문-시스템) |

`<플레이어>`에는 이름 대신 `@a`, `@p`, `@r`, `@s`와 `@a[distance=..10]` 같은 바닐라 선택자를 쓸 수 있습니다. `df family`의 구성원 이름과 `df auth`의 등록 이름 자리에도 사용할 수 있고, 이때는 선택된 플레이어의 등록 이름으로 바꿔 처리합니다. 리더 지정처럼 한 명만 받는 명령어는 한 명이 선택될 때만 동작합니다.

`darkforest.item-rules.bypass`는 금지 아이템과 토템 대기 시간을 적용받지 않으며 OP에게도 기본으로 주지 않습니다.

강화 창은 모루, 랜덤 인챈트 창은 인챈트 테이블, 파일런 메뉴는 파일런을 우클릭해 엽니다. 명령어로는 열 수 없습니다.

`darkforest.end.bypass`는 엔드 개방 시간, 폐쇄, 엔드시티 제한을 무시합니다. `darkforest.admin`에는 `darkforest.end.admin`이 포함됩니다. 예전 권한인 `enderedit.admin`과 `enderedit.bypass`도 계속 동작합니다.

## 디스코드 인증

디스코드에 등록된 플레이어만 접속을 허용할 수 있습니다. 인증은 `players.yml`의 `auth.enabled`로 켜고 끄며 기본값은 `true`입니다. `bypass-ops: true`이면 OP는 미등록 상태로도 접속할 수 있습니다.

### Discord 봇 준비

1. [Discord Developer Portal](https://discord.com/developers/applications)에서 애플리케이션과 봇을 만들고 토큰을 발급합니다.
2. OAuth 초대 링크에 `bot` 및 `applications.commands` scope를 포함하고 봇을 대상 서버에 초대합니다.
3. 봇에 채널 보기·메시지 보내기 권한을 부여합니다. 닉네임 변경이나 역할 지급을 쓸 경우 `Manage Nicknames` 및 `Manage Roles` 권한도 부여합니다.
4. 봇 역할을 변경 대상 멤버와 지급할 역할보다 위로 이동합니다. 서버 소유자의 닉네임은 봇이 바꿀 수 없습니다.
5. 개발자 모드에서 서버 ID를 복사하고 `players.yml`의 `auth.discord.token`, `guild-id`를 설정합니다. 토큰은 비밀번호처럼 취급하고 공개 저장소나 로그에 올리지 마세요.
6. 기본 `commands.prefix: "/"`는 Discord 슬래시 명령어를 사용합니다. `!` 등 다른 접두사를 쓰면 Bot 설정의 **Message Content Intent**도 활성화해야 합니다.
7. `/darkforest reload auth`를 실행하거나 서버를 재시작합니다. 디스코드 인증을 사용할 때는 서버가 Discord에 연결할 수 있어야 합니다.

`command-channel-id`를 지정하면 해당 채널에서만 일반 사용자의 등록 명령을 허용합니다. `register-role-ids`가 비어 있지 않으면 그 역할이 있는 멤버만 등록할 수 있습니다. `admin-role-ids`에 지정한 역할 또는 Discord `ADMINISTRATOR` 권한이 있으면 관리 명령을 사용할 수 있으며, 관리자는 채널·등록 역할·계정당 등록 수 제한의 영향을 받지 않습니다. `auth.max-per-discord`는 Discord 계정당 허용 등록 수이며 기본값은 `1`, `0`은 무제한입니다. `registered-role-id`는 등록 성공 시 지급할 선택 역할입니다.

### Discord 명령어

기본 접두사 `/`를 사용할 때의 기본 명령입니다. 이름은 `players.yml`의 `auth.commands`에서 바꿀 수 있습니다.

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
- `auth.rename.nametag: true`이면 머리 위 이름표도 바꿉니다. Paper와 Folia에서만 동작하며 버전 모듈이 필요합니다. [플랫폼별 차이](#플랫폼별-차이)를 참고하세요.
- 인증된 계정은 서버 whitelist 목록에 추가되지만, 플러그인이 `server.properties`의 `white-list=true`를 자동으로 켜지는 않습니다. 등록 삭제·차단 시 whitelist 항목도 자동 제거되지 않으므로, whitelist를 강제하거나 인증을 끌 때는 필요에 따라 `/whitelist remove <minecraftName>`으로 정리하세요.
- `plugins/Darkforest/info/user/<uuid>.json`에는 Minecraft UUID/이름, 표시 이름, Discord ID·이름·닉네임, 등록 시간·등록자와 세션별 유저 평가 점수·평균이 저장됩니다. 평가 데이터에는 평가자 UUID도 포함되므로 저장 파일을 볼 수 있는 운영자에게까지 익명인 것은 아닙니다. `info/state.json`에는 차단·삭제 기록과 등록 정지 상태가 저장됩니다. 기존 `info/users/` 파일은 자동으로 읽거나 옮기지 않으므로 필요한 경우 서버를 업데이트하기 전에 직접 새 형식으로 옮기세요. 이 파일에는 개인 식별 정보가 있으므로 백업을 보호하세요.

## Discord 유저 평가

`players.yml`의 `evaluation.enabled`와 `auth.enabled`를 켜고 Discord 봇을 설정하면 OP/`darkforest.admin` 또는 Discord 관리자 역할/`ADMINISTRATOR` 권한자가 `/df evaluation start` 또는 Discord `/평가시작`으로 평가를 시작할 수 있습니다. 취소는 `/df evaluation cancel` 또는 Discord `/평가취소`를 사용합니다. 모든 인증 등록자에게 Discord 계정을 연결해야 하며, 평가 시작 전에 `evaluation.discord.result-channel-id`에 결과를 게시할 텍스트 채널 ID를 지정하세요. 시작할 때 `유저평가` 카테고리와 인증된 Discord 계정별 비공개 읽기 전용 채널을 만들고, 평가자는 버튼으로 본인을 제외한 인증 등록자 각각의 체력·공격력·지능·예능감을 1~5점으로 평가합니다. 점수마다 평가자 UUID와 세션별 평균이 평가 대상자의 `info/user/<uuid>.json`에 저장되며, 봇 메시지는 평가자를 공개하지 않습니다. 진행 중인 세션과 Discord 채널 ID, 현재 평가 단계는 `plugins/Darkforest/evaluation/session.json`에 저장되어 재시작 후 자동 복구됩니다. 모든 투표가 끝나면 지정한 결과 채널에 사용자별 이름·마인크래프트 이름·프로필 이미지와 항목별 평균 점수(별점)를 게시한 뒤 평가 채널과 카테고리를 삭제합니다. 카테고리·채널 이름, 결과 채널 ID, 명령 이름, 항목 이름, 메시지 양식은 `players.yml`에서 바꿀 수 있습니다.

## 가문 시스템

`family.enabled`는 `auth.enabled`와 따로 켤 수 있습니다. 한 사람은 한 가문에만 소속될 수 있습니다.

| | 인증 켜짐 | 인증 꺼짐 |
|---|---|---|
| 구성원 이름 | 등록 이름(`userName`) | 마인크래프트 이름 |
| Discord 채널, 명령어, 알림 | 사용 가능 | 사용할 수 없음 |
| 유저 평가 별점 | 팀원 뽑기에 반영 | 모두 `default-rating` |

이미 만든 가문이 있을 때 인증 설정을 바꾸면 저장된 이름이 달라 구성원을 찾지 못할 수 있습니다.

 게임 내 가문 명령은 조회를 포함해 전부 OP 또는 `darkforest.admin` 권한이 필요합니다.

`team.yml`의 `family.require-membership`은 기본 `true`이며, 가문에 속하지 않은 인증 사용자의 접속을 거부합니다. 기존 사용자도 접속 전에 가문에 추가해야 합니다. `family.nether.enabled`가 켜져 있으면 가문별 Nether 월드로 포털 이동이 분리되고, `family.skin.follow-leader`는 접속 시 멤버에게 리더의 스킨을 적용합니다. `family.discord.enabled`를 켜면 가문별 비공개 카테고리·텍스트·음성 채널이 생성되고 Discord ID가 등록된 멤버에게만 권한이 부여되며, 가입 시 텍스트 채널에 알림을 보냅니다. 이름 형식과 알림 문구는 `team.yml`에서 바꿀 수 있습니다.

`world.border.size`는 월드 경계의 지름이며 기본 `40000`, 중심 `(0, 0)`일 때 X/Z 좌표 `-20000`부터 `20000`까지 허용합니다. `world.compass`는 기본적으로 플레이어가 있는 월드의 `(0, 0, 0)`을 나침반 목표로 설정합니다. 설정 변경 후 `/darkforest reload world`를 실행하면 기존 월드에도 즉시 적용됩니다.

| 게임 명령 | 설명 |
|---|---|
| `family create <familyName> [leaderName]` | 빈 가문을 만들거나 인증 사용자 한 명을 리더로 지정합니다. |
| `family remove <familyName>` | 가문과 소속 정보를 삭제합니다. |
| `family member <familyName> <memberName>` | 멤버를 추가합니다. 현재 리더를 지정하면 리더를 멤버로 강등합니다. |
| `family merge <가문1> <가문2> [우선순위]` | 두 가문을 합칩니다. 우선순위로 적은 가문이 남고, 다른 가문의 리더와 멤버는 모두 그 가문의 멤버가 됩니다. 생략하면 첫 번째 가문이 남습니다. |
| `family leader <familyName> <leaderName>` | 리더가 없는 가문에만 리더를 지정합니다. |
| `family kick <familyName> <memberName>` | 일반 멤버를 가문에서 추방합니다. 리더는 먼저 `member` 명령으로 강등해야 합니다. |
| `family list` / `family info <familyName>` | 가문 목록과 상세 정보를 조회합니다. |
| `family settings prefix <familyName> <MiniMessage>` | 가문 접두사를 설정합니다. `none` 또는 `-`는 접두사를 비웁니다. |
| `family settings description <familyName> <text>` | 가문 소개를 설정합니다. |
| `family settings max-members <familyName> <count>` | 가문별 최대 인원 한도를 지정합니다. `0`은 무제한입니다. |

Discord에서는 `/가문 생성`, `삭제`, `합병`, `멤버`, `리더`, `추방`, `목록`, `정보`, `접두사`, `소개`, `최대인원`을 사용합니다. 이름은 `team.yml`의 `discord.commands`에서 바꿀 수 있습니다. Discord의 모든 가문 명령은 `auth.discord.admin-role-ids`에 등록된 역할 또는 `ADMINISTRATOR` 권한이 필요합니다.

`team.yml`의 `family` 섹션에서 시스템 사용 여부, 전역 기본 인원 제한, 새 가문의 접두사·소개·인원 제한, 표시 형식을 설정할 수 있습니다. 기본 최대 인원은 리더를 포함해 4명입니다. 합병할 때는 `merge.ignore-max-members`가 켜져 있으면 넘을 수 있습니다. `default-max-members: -1`은 `max-members`를 상속하고 `0`은 무제한입니다. `display-format`은 `<prefix>`와 `<name>`을 지원하는 MiniMessage 형식입니다. 가문별 실제 리더·멤버·설정 데이터는 기존 저장 형식에 따라 `plugins/Darkforest/family/<familyName>.json`에 보존됩니다. 가문 접두사는 인증 이름 변경이 적용되는 채팅·탭 목록·접속 메시지에 함께 표시됩니다. 설정 파일이나 JSON 데이터를 직접 수정한 뒤에는 `/darkforest reload family`를 실행하세요.

## 팀 게임

`/darkforest start`를 실행하면 가문끼리 겨루는 게임이 시작됩니다. 설정은 `team.yml`, 진행 상태는 `plugins/Darkforest/game/state.json`에 있어 서버를 껐다 켜도 이어집니다.

1. 월드 경계 안에서 가문마다 서로 가장 먼 위치를 찾아 구성원을 함께 이동시킵니다. 위치는 `family/<가문>.json`의 `spawn`에 저장됩니다.
2. 리더에게 파일런을 지급합니다. 시작할 때 없던 구성원과 리더는 다음에 접속할 때 이동하고 지급받습니다.
3. 게임 중에는 가문 위치에서 부활합니다. 침대와 리스폰 정박기는 사용할 수 없습니다.
4. 죽으면 리더는 1시간, 구성원은 1일 동안 접속할 수 없습니다. 파일런에서 부활시킬 수 있습니다.

> `start.reset-previous`가 켜져 있으면 새 게임을 시작할 때 지난 게임의 파일런, 창고, 선물보관함, 사망 기록을 지웁니다.

채팅은 기본으로 막혀 있습니다(`chat.mode: blocked`). `family`로 바꾸면 같은 가문에게만, `all`로 바꾸면 모두에게 보입니다. `darkforest.chat.bypass` 권한이 있으면 제한을 받지 않습니다. 이 권한은 OP에게도 기본으로 주지 않습니다.

## 파일런

![파일런 메뉴와 하위 창](docs/images/pylon.png)

게임 중에 설치한 신호기는 가문의 파일런이 됩니다. 규칙과 비용은 `pylon.yml`의 `pylon`, 창 배치와 상점 품목은 같은 파일의 `pylon-menu`에서 바꿉니다.

| 단계 | 규칙 (기본값) |
|---|---|
| 설치 | 해수면 높이 이하에만 가능하고(`place.height`, `place.height-rule`) 위쪽이 하늘까지 비어 있어야 합니다. 위에는 배리어가 최대 높이까지 쌓입니다. 두 번째부터는 활성화된 자기 파일런의 보호 구역 안에만 설치할 수 있습니다. 제작대에서 바닐라 신호기와 같은 재료(유리 5, 네더의 별 1, 흑요석 3)로 만들 수 있고, 조합법은 `pylon.crafting`에서 바꿉니다. 아이템과 블록은 바닐라 신호기 모양 그대로입니다. |
| 활성화 | 아래에 철 블록 9개를 놓아 신호기가 켜지면 활성화됩니다. |
| 보호 구역 | 100×100, 높이 제한 없음. 같은 가문은 성급함 III·저항 I·신속 I, 다른 가문은 구속 I·채굴 피로 II·발광을 받습니다. |
| 파괴 | 가문의 리더만 부술 수 있습니다. 폭발이나 몹으로는 부서지지 않습니다. 창고의 아이템은 모두 떨어집니다. |
| 합병 | 다른 가문이 마지막 파일런을 부수면 그 가문의 구성원이 모두 부순 가문의 멤버가 됩니다. |

설치, 활성화, 비활성화, 침입, 파괴는 가문 전체에게 게임 메시지와 가문의 Discord 텍스트 채널로 알립니다. Discord 알림은 인증과 봇을 켰을 때만 동작합니다.

### 파일런 메뉴

활성화된 우리 가문의 파일런을 우클릭하면 열립니다.

| 메뉴 | 사용 | 내용 |
|---|---|---|
| 팀원 뽑기 | 리더 | 가문이 없는 사람 중 한 명을 뽑습니다. 한 번 누르면 머리가 돌아가고, 다시 누르면 비용을 내고 천천히 멈춥니다. 다이아몬드 64개이며 멤버가 늘 때마다 2배입니다. |
| 부활 | 모두 | 접속이 막힌 구성원을 풀어 줍니다. 에메랄드 32개에서 남은 시간에 비례해 줄고, 다시 죽을 때마다 2배입니다. |
| 경험치 상점 | 모두 | 레벨로 강화석, 마법가루, 불사의 토템, 파일런을 삽니다. |
| 정찰용 겉날개 | 리더 | 1분 뒤 10블록 안의 구성원을 태우고 날아오릅니다. 착지하면 원래 흉갑을 돌려받습니다. 가문마다 3시간에 한 번입니다. |
| 선물보관함 | 리더 | 게임 중에 얻은 강화석과 마법가루가 인벤토리 대신 여기에 모입니다. |
| 파일런 창고 | 모두 | 파일런마다 하나씩 있는 공용 창고입니다. |
| 구성원 | 모두 | 가문 구성원의 역할, 접속 여부, 남은 사망 접속 제한 시간을 봅니다. |
| 파일런 목록 | 모두 | 우리 가문 파일런의 좌표, 거리, 활성화 여부를 봅니다. |
| 기록 | 모두 | 침입, 설치, 파괴, 영입, 부활 등 최근 일을 봅니다. |
| 알림 설정 | 리더 | 침입 알림과 파일런 상태 알림을 게임과 Discord별로 켜고 끕니다. |
| 파일런 재획득 | 리더 | 구성원을 추방하고 적에게 잃은 파일런을 다시 얻습니다. |

**기능 켜고 끄기.** `pylon.features`에서 메뉴의 기능을 하나씩 끌 수 있습니다. 끈 기능은 메뉴에 보이지 않고 API로도 사용할 수 없습니다. 리더 전용 여부, 위치, 모양은 `pylon-menu.main.items`에서 바꿉니다.

```yaml
pylon:
  features:
    storage: false      # 파일런 창고를 사용하지 않음
  storage:
    rows: 5             # 한 페이지의 줄 수 (1~6, 여러 페이지면 최대 5)
    pages: 3            # 페이지 수 (1~100)
    blocked-items: ["*SHULKER_BOX"]   # 넣을 수 없는 아이템
```

`/darkforest pylon settings storage pages 3`처럼 게임 안에서도 바꿀 수 있습니다. 줄 수나 페이지 수를 줄여 자리가 모자라면 넘친 아이템은 다음에 창고를 여는 사람 앞에 떨어집니다.

**버튼 추가.** `pylon-menu.main.custom`에 명령어를 실행하는 버튼을 넣을 수 있고, 상점 품목은 `pylon-menu.shop.offers`에 원하는 만큼 추가할 수 있습니다. 애드온은 `pylons().registerButton(...)`을 사용합니다.

**팀원 뽑기 확률**은 유저 평가의 별점으로 정합니다. 후보를 넣었을 때의 가문 평균이 `target-average`(기본 4.0)에 가까운 순서로 조금씩 유리합니다. 예를 들어 구성원이 4.4, 4.6, 3.3이면 3.7점에 가까운 후보가 가장 유리합니다. 확률 수식은 `pylon.recruit.algorithm.weight`에서 바꿀 수 있고, 평가가 없는 사람은 `default-rating`으로 계산합니다.

### 파일런 재획득

적이 파일런을 부수면 가문은 잃은 개수만큼 다시 얻을 수 있습니다. 메뉴의 파일런 재획득이나 `/darkforest redeem`을 15초 안에 두 번 실행하면, 리더를 제외한 구성원 한 명이 무작위로 추방되고 리더가 파일런을 받습니다. 추방할 인원, 받을 개수, 조건은 `pylon.redeem`에서 바꿉니다.

네더의 별로 신호기를 만들거나 경험치 상점에서 사면 추방 없이 얻습니다. 마지막 파일런까지 잃으면 `break.merge-on-last`에 따라 합병되므로 재획득할 수 없습니다.

## 금지 아이템과 불사의 토템

`world.yml`의 `item-rules`에서 설정합니다.

- **금지 아이템.** 기본은 겉날개와 엔더 상자입니다. 제작, 전리품, 줍기, 상자에서 꺼내기, 사용(설치, 열기, 활공)을 막으며 `banned.block`에서 하나씩 끌 수 있습니다. 정찰용 겉날개와 `items.yml`에 정의한 아이템, 크리에이티브 모드는 제한하지 않습니다. 이미 가지고 있는 아이템을 지우지는 않습니다. `banned.block.use`를 끄면 기존 엔더 상자에서 물건을 꺼낼 수 있습니다.
- **토템 대기 시간.** 토템이 발동하면 5분 동안 다시 발동하지 않아 들고 있어도 죽습니다. 접속 종료 아바타가 쓴 토템도 주인의 대기 시간으로 계산하고, 재접속하거나 서버를 다시 켜도 유지됩니다.

## 접속 종료 아바타

등록된 플레이어가 나가면 인벤토리와 체력, 스킨 프로필을 저장하고 같은 스킨의 네이티브 Mannequin 엔티티를 남깁니다. `players.yml`의 `avatar.pose`로 `SLEEPING` 등 마네킹 자세를 설정할 수 있으며, Discord 인증을 사용하지 않는 서버는 `registered-only: false`로 설정할 수 있습니다.

- 주인이 다시 접속하면 아바타가 제거되고 저장된 상태가 복구됩니다. 서버 재시작 후에도 저장 데이터로 아바타를 복구합니다.
- 아바타는 공격받아 죽을 수 있으며, `death.kill-on-join`이 켜져 있으면 주인은 다음 접속 때 사망 처리됩니다. 드롭 위치와 `keepInventory` 게임 규칙 적용 여부도 `death`에서 설정합니다.
- 우클릭 GUI는 기본 45칸입니다. 1번 칸은 주인의 머리, 3~6번은 방어구, 8번은 왼손, 9~35번은 인벤토리, 36~44번은 핫바입니다. 아이템 복제 방지를 위해 일부 대량 이동 조작은 막힙니다.
- `gui.restrict-armor-slot`은 방어구 위치를 제한하고, `gui.binding-curse`는 귀속 저주 아이템을 잠급니다. `hitbox` 설정으로 누운 자세에서 공격 판정을 보조할 수 있습니다.
- 청크를 계속 유지하는 `keep-chunk-loaded: true`는 인원이 많은 서버에서 부하를 높일 수 있습니다. 운영 상황에 맞게 조정하세요.

아바타 설정은 `players.yml`, 저장 경로는 `plugins/Darkforest/info/avatars/<uuid>.json`입니다. 이 파일에는 오프라인 중인 플레이어 인벤토리 원본이 있으므로 임의로 지우거나 편집하지 마세요. 데이터가 손상된 경우 해당 플레이어의 접속이 차단될 수 있으며, 복구 후 `/darkforest reload avatar`를 실행합니다. 플러그인을 제거하기 전에 각 아바타 주인이 한 번 접속해 저장 상태를 복구하도록 하세요.

## 설정 파일 전체 목록

설정 파일은 주석을 포함한 기본 예제로 제공됩니다. 주석(`#`)은 설명일 뿐 YAML 값으로 읽히지 않으므로 필요한 값만 수정하고 주석은 자유롭게 유지하거나 보강할 수 있습니다.

| 서버 파일 | 내용 |
|---|---|
| `config.yml` | 강화·인챈트·텍스처 사용 여부, 공용 파티클과 소리(`feedback`), 강화 기록(`logging`), 능력치·특수 능력·비용 종류별 on/off(`registry`) |
| `world.yml` | 월드 경계와 나침반(`world`), 게임룰과 핑 표시(`gamerules`), 금지 아이템과 토템 대기 시간(`item-rules`), 네더 화염과 워든 드롭, 엔드 일정·드래곤·폐쇄·전리품·메시지(`end-messages`) |
| `players.yml` | Discord 인증(`auth`), 유저 평가(`evaluation`), 접속 종료 아바타(`avatar`) |
| `team.yml` | 가문(`family`), 팀 게임의 시작·산개·부활·사망 접속 제한·채팅(`game`) |
| `pylon.yml` | 파일런 기능 on/off, 설치·보호 구역·파괴·창고·뽑기·부활·정찰·알림(`pylon`), 메뉴 배치와 상점 품목(`pylon-menu`) |
| `items.yml` | 커스텀 아이템(`custom`), 강화 장비 그룹(`groups`), 강화·인챈트 비용과 환급·보호(`costs`) |
| `enhance.yml` | 강화 단계·확률·월드 제한, 단계 표시와 lore, 강화 창, 결과 메시지·소리·파티클 |
| `abilities.yml` | 강화 능력치 7개(`attributes`)와 특수 능력 14개(`skills`)의 대상 그룹과 수치 |
| `enchant.yml` | 랜덤 인챈트 후보·슬롯·저주·고정, 인챈트 창과 고정 창, 표시, 메시지·소리·파티클 |
| `plugin.yml` | 플러그인 메타데이터, 의존성·기본 권한 (서버 설정용이 아님) |

강화와 인챈트 비용은 `items.yml`의 `costs`에서 함께 관리하며, 같은 파일의 `custom`에 정의한 아이템을 두 기능과 전리품, 파일런 상점에서 공용으로 참조합니다. 다른 플러그인이 추가한 능력의 설정은 `enhance/attributes/<ID>.yml` 또는 `enhance/skills/<ID>.yml`에 따로 저장됩니다.

`plugins/Darkforest/`의 `data.yml`, `info/`, `enhance/enhance-log.txt`는 실행 중 생성·갱신되는 데이터입니다. `data.yml`에는 드래곤 처치에 따른 엔드 폐쇄 상태가, `info/`에는 인증 및 아바타 저장 데이터가 들어갑니다.

### 기본값 빠른 참조

아래 값은 JAR에 포함된 기본 YAML 템플릿 기준입니다. 서버의 YAML에서 키를 생략하면 이 기본값이 적용됩니다. 강화 단계별 효과를 자세히 바꾸려면 `abilities.yml`을 조정하세요.

| 파일/기능 | 기본 동작 |
|---|---|
| `config.yml` | `enhance.enabled: true`, `enchant.enabled: true`, `textures.enabled: true`, `debug: false`입니다. 공용 파티클은 꺼지고 아이템 hover와 선택 클릭 소리는 켜져 있습니다. |
| `world.yml` 엔드 | 엔드는 서울 시간 매일 09:00부터 2시간 열리고, 드래곤 체력은 400·근접 피해는 15입니다. 처치하면 경험치 대신 총 가치 0~1,000,000만큼의 마법가루와 강화석(개당 10,000)을 흩뿌립니다. |
| `players.yml` 인증 | Discord 인증 활성화, OP 우회 비활성화, `userName` 사용 및 게임 표시명·Discord 닉네임 변경 활성화입니다. |
| `players.yml` 아바타 | 아바타 활성화, 등록자만 생성, 청크 유지 활성화입니다. |
| `world.yml` 게임룰 | `keep-inventory`와 팬텀 소환은 꺼지고 탭 핑 표시는 켜져 있습니다. |
| `enhance.yml` | 최대 10강, `on-fail` 확률 모드, 안전망 검사는 20틱마다입니다. 1~5강 성공 확률은 100/90/80/70/60%, 6~10강은 50%입니다. |
| `items.yml` | 검·창·도끼·도구·활/쇠뇌·방어구·겉날개·말/앵무조개 갑옷 등 17개 강화 그룹과 마법가루·강화석·보호석 정의입니다. |
| `items.yml` 비용 | 강화 시도는 강화석 1개, 환급률은 0%, 보호 기능은 꺼져 있습니다. 인챈트 굴리기와 고정은 마법가루를 사용하며 고정 비용은 횟수마다 2배, 고정 해제는 비활성화입니다. |
| `enchant.yml` | 책을 제외한 모든 재료가 대상, 슬롯은 1개에서 최대 8개, 저주별 확률은 0.1%, 일반 인챈트 가중치는 동일하고 레벨은 균등 무작위입니다. |

강화 능력치의 기본 최대 단계 수치는 다음과 같습니다. `abilities.yml`에서 각 능력의 `targets`로 그룹·단계·수치를 바꾸거나 `levels`로 단계별 값을 지정할 수 있습니다.

| `attributes` | 기본 대상 및 최대 단계 효과 |
|---|---|
| `attack-speed` | 검 공격 속도 +100% |
| `damage-boost` | 활/쇠뇌 원거리 피해 +100%, 도끼·창 근접 피해 +10, 철퇴 근접 피해 +50% |
| `mining-efficiency` | 곡괭이·삽·괭이 채굴 효율 +100% |
| `projectile-count` | 삼지창 추가 투사체 10개(퍼짐 6도, 추가 투사체 상한 30) |
| `max-health` | 흉갑·레깅스·겉날개 최대 체력 +20(하트 10칸) |
| `armor` | 투구 방어력 +5, 말·앵무조개 갑옷 방어력 +10 |
| `move-speed` | 부츠 이동 속도 +50% |

특수 능력은 기본적으로 해당 장비의 최대 강화에서 해금됩니다. 기본 장비별 효과는 다음과 같습니다.

| `skills` | 기본 대상과 효과 |
|---|---|
| `invulnerability-ignore` | 검: 적중 후 대상 무적시간을 0틱으로 설정 |
| `shield-delete`, `shield-break` | 활/쇠뇌는 방패 삭제, 창은 방패 파괴 |
| `armor-ignore` | 도끼: 대상 방어력 5 무시 |
| `stun` | 철퇴: 대상 최대 체력의 30% 이상 피해 시 20틱 기절, 공격/상호작용 차단 |
| `double-drop`, `auto-pickup` | 곡괭이 광석·고대 잔해 및 괭이 작물 드롭 2배(확률 100%); 삽은 블록 드롭 자동 줍기 |
| `thunder-strike` | 삼지창: 적중 시 번개와 추가 피해 6, 추가 투사체에는 미적용 |
| `damage-immunity` | 겉날개 낙하/벽 충돌, 레깅스 화염/용암, 투구 익사 피해 면역 |
| `damage-reduction`, `thorns` | 말·앵무조개 갑옷 피해 25% 감소, 흉갑은 근접 피해 30% 반사 |
| `double-jump` | 부츠: 공중 점프 도약, 수평 속도 1.2·수직 0.45, 재사용 20틱·피해 후 제한 30틱 |
| `unbreakable`, `life-steal` | 모든 강화 장비 내구도 소모 방지; 검은 적중마다 체력 2 회복 |

설정 파일의 주석에는 필드별 허용값과 기본값이 들어 있습니다. 전체 설정은 한꺼번에 덮어쓰지 말고 필요한 키만 수정하세요.

### 설정 반영과 기본값
- `/darkforest reload` 또는 `/darkforest reload all`: 공용 피드백·비용·아이템과 강화, 랜덤 인챈트, 엔드/네더, 인증, 아바타, 게임룰 설정을 다시 읽습니다.
- `/darkforest reload item`: `items.yml`의 아이템, 장비 그룹, 비용을 다시 읽고 강화와 인챈트에 적용합니다.
- `/darkforest reload enhance`: `enhance.yml`과 `abilities.yml`, 아이템 그룹, 강화 비용을 다시 읽습니다.
- `/darkforest reload enchant`: 랜덤 인챈트 설정과 활성 아이템 상태를 다시 읽습니다.
- `/darkforest reload end`: `world.yml`의 엔드와 네더 설정을 다시 읽고 관련 반복 작업을 재시작합니다.
- `/darkforest reload auth`: 인증 설정과 등록 파일을 다시 읽고 디스코드 봇을 재시작합니다.
- `/darkforest reload pylon`: `pylon.yml`을 다시 읽습니다. 창고의 줄 수와 페이지 수를 적용하기 위해 열려 있는 창고 창은 닫힙니다.
- `/darkforest reload avatar`: `players.yml`의 아바타 설정을 다시 읽고 아바타를 다시 소환합니다.
- `/darkforest reload gamerule`: `world.yml`의 게임룰을 다시 읽고 설정한 게임룰을 적용합니다.
- `enhance.yml`의 `stats.tick-interval`은 외부 플러그인이 직접 바꾼 장비 상태를 찾는 안전망 주기입니다. 일반 장비 변경은 이벤트 후 다음 틱에 반영되며 `/darkforest reload enhance` 후 주기 변경도 적용됩니다.
- 기능별 설정 파일은 누락 시 JAR의 기본 파일로 생성됩니다. 예전 구조의 설정 파일은 처음 시작할 때 자동으로 옮깁니다.
- `config.yml`의 `logging.enhance-results`를 켜면 `logging.max-size-mb`(기본 10MB)와 `logging.max-files`(기본 5개)에 따라 강화 기록이 회전합니다.
- `plugin.yml`의 권한 변경은 플러그인 재빌드와 서버 재시작이 필요합니다.

### YAML 작성 규칙
- 들여쓰기는 공백을 사용하고 같은 계층의 들여쓰기 폭을 일관되게 유지합니다. 탭 문자로 들여쓰지 마세요.
- 시간은 `1d2h30m10s` 형식이며, 숫자만 쓰면 초입니다. 시각과 날짜는 YAML이 숫자로 오해하지 않도록 따옴표로 감싸세요. 예: `"19:00:00"`, `"2026-12-25 20:00:00"`.
- 플레이어에게 표시되는 대부분의 문구는 MiniMessage를 사용합니다. 예: `"<gold>강화 성공</gold>"`; 꺾쇠 괄호를 일반 문자로 표시하려면 MiniMessage escaping 규칙을 따르세요.
- 아이템 재료명은 Bukkit `Material` 이름(예: `DIAMOND_SWORD`), 그룹명은 `items.yml`의 `groups` 키를 사용합니다. 그룹 키를 상세 효과/비용 YAML에서 잘못 쓰면 효과가 적용되지 않거나 로그 경고가 발생할 수 있습니다.
- 숫자 확률은 퍼센트 단위로 적고, 효과별 `levels`를 지정하면 `total` 기반 직선 증가보다 단계별 값이 우선합니다.

## 운영자 설정 가이드

### 강화 대상·단계·확률
`items.yml`의 `groups` 키(예: `sword`)는 다른 효과 YAML의 `targets`와 `costs.enhance.costs.groups`에서 공통으로 참조합니다. `match`는 재료명 패턴이며 `*`는 임의 문자열, `exclude`는 그룹에서 제외할 패턴입니다. 예를 들어 `"*_SWORD"`는 모든 검, `"WOODEN_*"`은 나무 도구입니다. 특정 그룹에서만 최대 단계를 바꾸거나 확률을 다르게 하려면 해당 그룹에 `max-level`과 `chances`를 지정합니다.

`enhance.yml`의 `chances` 키는 시도 후 도달할 목표 강화 단계입니다. `"7"`은 6강에서 7강으로 시도하는 확률이며 `"1-5"`처럼 구간을 쓸 수 있습니다.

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

능력치의 `mode`는 `percent`(기본 attribute 값에 비례해 증가) 또는 `flat`(수치를 그대로 더함)입니다. 특수 효과별 추가 키와 적용 방식을 포함한 예제는 `abilities.yml` 주석을 참고하세요. `config.yml`의 `registry.stats`, `registry.skills`에서 ID별로 효과를 끌 수 있습니다.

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
`items.yml`의 `costs`에서 쓸 수 있는 내장 비용 타입은 `item`, `exp-level`, `exp-points`, `food`, `health`, `money`입니다. `money`는 Vault 경제 연동이 있어야 실제 사용할 수 있습니다. `items.yml`의 `custom:` 아래 커스텀 아이템을 정의한 뒤 `costs`에서 ID를 참조하고, `/darkforest item give <플레이어> <id> [수량]`으로 지급할 수 있습니다. 커스텀 아이템에는 인챈트, 내구도 무한, 겹치는 개수, 희귀도도 지정할 수 있습니다(`items.yml` 위쪽 주석 참고).

비용 단계 키는 목표 강화 단계이며, 항목이 없으면 비용이 없습니다. `default`에 전역 비용을 넣고 `groups` 아래 그룹별 비용으로 덮어쓸 수 있습니다. `refund`는 결과별 환급률(0~100%)입니다. `protections`는 파괴/하락 결과 때 보호 아이템을 소모해 결과를 단계 유지 실패로 바꿉니다. 해당 기능의 재료 비교 기준(`match`), 적용 단계(`levels`), 그룹(`groups`)을 주석과 함께 조정하세요.

### 아이템 lore와 GUI
`enhance.yml`의 `display`는 강화 단계 표기를 별 또는 숫자로 정하고, `lore.layout`은 아이템 lore에 붙는 블록의 순서를 정합니다. `lore.stats.mode`는 `custom`(사용자 템플릿) 또는 `minecraft`(바닐라 속성 툴팁 형태)입니다. `minecraft` 모드는 실제 능력치가 없는 투사체 수 같은 값도 `extra-lines`로 보일 수 있습니다. `lore.enabled: false`이면 단계 표기만 남기고 능력치/특수 능력 lore를 끕니다.

효과 줄 템플릿에서 자주 쓰는 값은 `<name>`, `<value>`, `<unit>`, `<level>`, `<max>`, `<req>`, `<group>`, `<id>`입니다. 그룹별 추가 단순 설정값도 `<ticks>`처럼 사용할 수 있습니다. 숫자 서식은 `<value:1:sign>`(소수 1자리, 양수에 `+`) 및 `<value:int>` 등을, 계산식은 `<math:'duration_ticks/20':1>` 형태를 사용합니다. 계산식은 `+ - * / % ( )`, `min`, `max`, `pow`, `floor`, `ceil`, `round`, `abs`를 지원합니다.

GUI의 `rows`는 1~6, `target-slot`과 각 GUI 아이템 `slot`은 0부터 시작하는 슬롯 번호입니다. `filler`, `target-empty`, `info`, `anvil`, `decorations`의 재료·이름·lore·툴팁을 바꿀 수 있습니다. `design`은 배경 텍스처, 각 아이템의 `texture`는 리소스팩을 적용한 플레이어에게 보일 텍스처입니다. [텍스처 바꾸기](#텍스처-바꾸기)를 참고하세요.

강화 GUI에서 클릭과 드래그는 모두 취소되며, 아이템 이동·shift-click·핫바 스왑으로 강화 재료를 복제하거나 빼낼 수 없습니다. `EnhanceEvent`는 비용 차감 전에 발생하므로 취소하면 비용과 아이템이 바뀌지 않습니다. 시도 처리는 동기 이벤트 안에서 끝나고 GUI를 닫아도 작업이 중간에 남지 않지만, 프로세스 강제 종료나 디스크 손상까지 비용·인벤토리 저장의 원자성을 보장하는 트랜잭션은 아닙니다. `EnhancedEvent`는 결과 반영 이후 발행되며 취소용 이벤트가 아닙니다.

### 엔드·네더
- `world.yml`의 엔드 스케줄은 `FIXED`, `DAILY`, `WEEKLY`, `MONTHLY`를 지원합니다. 하나라도 현재 열려 있는 스케줄이 있으면 엔드가 열립니다. `end-access.enabled: false` 또는 유효 스케줄이 없으면 일정 제한 없이 열립니다. 단, 드래곤 처치로 저장된 폐쇄 상태는 별도이며 `/darkforest end reopen`으로 해제해야 합니다. 시간대는 `timezone`으로 지정합니다.
- `world.yml`의 `dragon`에서 체력, 근접 공격 피해, 처치 보상(`rewards`), 브레스, 번개·졸개·포효·운석 스킬을 조정하고, `end-close`에서 드래곤 처치 후 엔드 폐쇄 시점을 설정합니다. `end-city`와 전리품도 이 파일에서, `nether-fire`와 `warden-drop`은 `world.yml`에서 관리합니다.

## 랜덤 인챈트 시스템

`config.yml`의 `enchant.enabled`가 켜져 있으면 인챈트 테이블을 열 때 바닐라 대신 랜덤 인챈트 GUI를 표시합니다. 개별 규칙은 `enchant.yml`에서 설정합니다. 해당 파일의 주석에는 필드별 설명과 수식 문법이 포함되어 있습니다.

### 동작 방식

- `items.include`와 `items.exclude`는 재질 이름 패턴으로 대상 아이템을 결정합니다. 기본값은 책을 제외한 모든 재질이며, 해당 아이템에 적용할 수 있는 활성 인챈트가 하나 이상 있어야 합니다.
- 아이템마다 인챈트 슬롯이 있으며 처음에는 `count.initial`(기본 1)개입니다. 굴릴 때마다 `count.growth`의 수식·표·고정 확률로 슬롯 증가를 판정하고, `count.max`까지 확장할 수 있습니다. 새 슬롯은 기본적으로 다음 굴리기부터 사용됩니다.
- 굴리면 고정하지 않은 인챈트는 제거되고 사용 가능한 슬롯 수만큼 다시 선택됩니다. 고정한 인챈트는 유지되며, 인챈트 풀과 레벨 분포는 `enchants.default`, `enchants.list`, `levels`에서 제어합니다.
- 저주는 일반 인챈트와 별도로 저주별 확률로 판정됩니다. `permanent-lock: true`이면 일반 굴림이나 GUI 고정 해제로 제거되지 않지만, 관리자는 `/darkforest enchant unlock <인챈트>`로 강제 해제할 수 있습니다. 운영 서버에서는 `curses` 확률과 `max-per-roll`을 신중히 조정하세요.
- `roll.costs`는 굴릴 때, `lock.costs`는 인챈트를 고정할 때 소모됩니다. 비용은 아이템·경험치·음식·체력·Vault 돈 및 등록된 비용 타입을 지원하며 수식과 비용 증가 규칙을 설정할 수 있습니다. 고정 해제는 기본 비활성화(`unlock.enabled: false`)입니다.
- `restrictions.worlds`에서 월드 허용/차단 목록을 정하고, `gui` 및 `lock-gui`에서 창·슬롯·아이콘·문구를 바꿀 수 있습니다. 설정 문구는 MiniMessage 형식, 슬롯 번호는 0부터 시작합니다.

명령어는 [명령어와 권한](#명령어와-권한)을 참고하세요. `/darkforest reload enchant`는 설정을 다시 읽고 활성 아이템 상태를 갱신합니다.

## 확장 API

애드온은 `darkforest-api`만 컴파일 의존성으로 사용합니다. 모든 공개 타입에 한국어 Javadoc이 있고 소스 JAR도 함께 배포되므로 IDE에서 바로 볼 수 있습니다.

| 진입점 | 역할 |
|---|---|
| `Darkforest.get()` | 실행 중인 서비스. 선택 의존성이면 `Darkforest.find()` 사용 |
| `enhance()` 또는 `EnhanceApi.get()` | 강화 단계·확률·비용 조회, 창 열기, 능력치와 특수 능력 등록, lore |
| `enchant()` 또는 `EnchantApi.get()` | 랜덤 인챈트 조회, 굴리기, 고정, 창 열기 |
| `items()` | 강화석·마법가루 등 커스텀 아이템 생성, 식별, 지급, 회수, 개수 세기 |
| `costs()` | 강화와 인챈트가 함께 쓰는 비용 종류 registry |
| `families()` | 가문 조회, 같은 가문인지와 리더인지 확인, 접속 중인 구성원 |
| `avatars()` | 접속 종료 아바타 조회, 엔티티가 아바타인지 확인 |
| `end()` | 엔드 상태와 다음 개방 시각 조회, 개방, 폐쇄 해제 |
| `game()` | 팀 게임 시작과 종료, 진행 여부, 가문 시작 위치, 사망 접속 제한과 죽은 횟수, 부활 |
| `pylons()` | 파일런과 보호 구역 조회, 메뉴 열기와 버튼 추가, 창고·선물보관함·기록 조회, 기능 on/off 확인 |

### 의존성 추가

```kotlin
repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:1.21.9-R0.1-SNAPSHOT") // 또는 paper-api
    compileOnly("io.github.snow1026:darkforest-api:<버전>")
}
```

```yaml
# plugin.yml
depend: [Darkforest]
folia-supported: true # Folia에서도 쓸 때
```

API 클래스를 애드온 JAR에 포함하지 마세요. Maven group ID(`io.github.snow1026`)와 Java 패키지(`io.github.lumpq`)는 서로 다릅니다.

### 규칙

- **텍스트**는 모두 MiniMessage 문자열입니다. 플레이어가 입력한 값은 `SnowText.escape(...)`로 감싸세요. Spigot에서는 색과 장식만 표시됩니다.
- **스레드**는 별도 설명이 없으면 메인 스레드입니다. Folia에서는 전달하는 플레이어나 엔티티를 소유한 region의 스레드에서 호출하세요. SnowLib의 `SnowScheduler`를 쓰면 세 플랫폼에서 같은 코드로 처리할 수 있습니다.
- 애드온이 등록한 능력치, 특수 능력, 비용 종류, lore 요소는 애드온이 꺼질 때 자동으로 해제됩니다.

### 아이템, 가문, 아바타, 엔드

```java
Darkforest darkforest = Darkforest.get();

// 강화석 3개 지급, 마법가루 개수 확인
darkforest.items().give(player, ItemApi.ENHANCE_STONE, 3);
int dust = darkforest.items().count(player, ItemApi.ENCHANT_DUST);

// NPC를 누르면 강화 창 열기
darkforest.enhance().open(player);

// 같은 가문이면 공격 취소
if (darkforest.families().sameFamily(attacker, victim)) event.setCancelled(true);

// 아바타는 보호 구역 검사에서 제외
Optional<UUID> owner = darkforest.avatars().ownerOf(entity);

// 이벤트 보상으로 엔드 개방
if (darkforest.end().state() == EndState.SCHEDULE_CLOSED) darkforest.end().open();
```

### 이벤트

| 이벤트 | 시점 |
|---|---|
| `EnhanceEvent` / `EnhancedEvent` | 비용을 받기 전(취소와 확률 변경 가능) / 결과를 반영한 뒤 |
| `EnchantRollEvent` / `EnchantRolledEvent` | 굴리기 전(취소 가능) / 굴린 뒤 |
| `EnchantLockEvent` / `EnchantLockedEvent` | 고정·해제 전(취소 가능) / 뒤 |
| `FamilyChangeEvent` | 가문이 생성, 변경, 삭제된 뒤 |
| `FamilyMergeEvent` | 두 가문이 합쳐진 뒤 |
| `GameStateChangeEvent` | 팀 게임이 시작되거나 끝난 뒤 |
| `PylonEvent` | 파일런이 설치, 활성화, 비활성화, 파괴된 뒤 |
| `PylonPlaceEvent` | 파일런을 설치하기 직전(취소 가능) |
| `PylonMenuOpenEvent` | 파일런 메뉴를 열기 직전(취소 가능) |
| `PylonIntrusionEvent` | 다른 가문이 보호 구역에 들어온 순간(취소하면 알림과 기록을 남기지 않음) |
| `PylonRedeemEvent` | 구성원을 추방하고 파일런을 다시 얻기 직전(취소 가능) |
| `ItemGiveEvent` | 커스텀 아이템을 지급하기 직전(취소와 개수 변경 가능) |
| `AvatarDeathEvent` | 아바타가 죽은 뒤 |
| `EndStateChangeEvent` | 엔드가 열리거나 닫힌 뒤 |

이벤트가 제공하는 아이템은 복사본입니다. `roll`, `lock`, `unlock`, `setCapacity`, `clear`처럼 API로 직접 바꾸는 동작은 비용을 받지 않고 이벤트도 발생시키지 않습니다.

### SnowLib에서 바로 쓰기

Darkforest는 SnowLib registry에 다음 항목을 등록합니다. SnowLib을 쓰는 플러그인의 메시지와 YAML 창에서 코드 없이 사용할 수 있습니다.

| 종류 | 이름 | 내용 |
|---|---|---|
| placeholder | `<darkforest_level>` | 손에 든 장비의 강화 단계 |
| placeholder | `<darkforest_family>` | 가문 이름. 없으면 빈 값 |
| placeholder | `<darkforest_end>` | `열림` 또는 `닫힘` |
| GUI action | `darkforest_enhance`, `darkforest_enchant` | 강화 창, 랜덤 인챈트 창 열기 |

### 사용자 정의 일반 능력치

`EnhanceStat`을 구현합니다. `bucket(binding)`이 null이 아니면 장착 중인 아이템들의 `Active.value()`를 묶음별로 합산해 `apply(entity, totals)`에 전달합니다. 이벤트로 처리하는 능력치는 `bucket`에서 null을 반환하고 `activeOn(entity)`로 조회합니다. Bukkit `Listener`도 구현하면 등록할 때 이벤트까지 연결됩니다.

```java
package example.addon;

import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.Binding;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExampleAddon extends JavaPlugin {
    @Override
    public void onEnable() {
        EnhanceApi.get().registerStat(new DamageReductionStat(this));
    }

    public record DamageReductionStat(Plugin owner) implements EnhanceStat, Listener {
        @Override
        public String id() { return "addon-damage-reduction"; }

        @Override
        public String bucket(Binding binding) { return null; } // 이벤트에서 직접 처리

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamage(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof LivingEntity entity)) return;
            double percent = 0;
            for (Active active : activeOn(entity)) percent += active.value();
            if (percent > 0) event.setDamage(event.getDamage() * Math.max(0, 1 - percent / 100.0));
        }
    }
}
```

설정은 애드온 JAR의 `src/main/resources/enhance/attributes/addon-damage-reduction.yml`에 둡니다.

```yaml
lore:
  name: "피해 감소"
  unit: "%"
targets:
  chestplate:
    level: max
    total: 15
```

`config.yml`의 `registry.stats.addon-damage-reduction`으로 켜고 끌 수 있습니다. 단계별 값은 `total` 또는 `levels`로 설정합니다.

### 사용자 정의 특수 능력

`EnhanceSkill`을 구현합니다. `mainHand(entity)`는 주로 쓰는 손, `projectile(projectile)`은 발사 순간 기록된 정보, `attackerActive(damager)`는 공격자 기준으로 활성 능력을 조회합니다.

```java
import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.Plugin;

public record ExampleSkill(Plugin owner) implements EnhanceSkill, Listener {
    @Override
    public String id() { return "addon-example"; }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        Active active = mainHand(event.getPlayer());
        if (active == null) return;
        // active.value(), active.settings(...) 등으로 효과를 처리
    }
}
```

`EnhanceApi.get().registerSkill(new ExampleSkill(this))`로 등록하고 `enhance/skills/addon-example.yml`에 대상과 해금 단계를 둡니다. `targets.<그룹>`의 숫자·문자열·불리언 값은 `active.binding().params()`와 lore 치환자로 쓸 수 있고, `parseSettings`를 재정의하면 `active.settings(...)`로 전용 설정 객체를 받을 수 있습니다.

### 사용자 정의 비용

`CostType`을 구현해 `id()`, `owner()`, `parse(ConfigurationSection, CostItems)`를 제공하고 `Darkforest.get().costs().register(...)`로 등록합니다. YAML에서는 `type: <등록한 id>`를 사용합니다. `CostEntry`의 `refund`를 구현해야 여러 비용 중 하나가 실패했을 때 되돌릴 수 있습니다.

### 이전 API에서 옮기기

| 이전 | 현재 |
|---|---|
| Adventure `Component`를 주고받던 메서드와 이벤트 메시지 | MiniMessage `String` |
| `LoreSection`의 `List<Component>` | `List<String>` |
| `new CostItems.Def(...)` | `itemModel` 뒤에 `texture` 추가 (없으면 `null`) |
| `io.github.lumpq.darkforest.api.*` 및 `enhance.api`, `enchant.api`, `common.cost` | `io.github.lumpq.darkforest.{enhance,enchant,cost}` |
| `DarkforestApi.find()` (`ServicesManager`) | `Darkforest.get()` / `Darkforest.find()` |
| 정적 `EnhanceApi.getLevel(item)` | `EnhanceApi.get().level(item)` |
| `EnhanceApi.registerCostType(type)` | `Darkforest.get().costs().register(type)` |
| `extends EnhanceStat` / `extends EnhanceSkill` | `implements EnhanceStat` / `implements EnhanceSkill` |

## 모듈 구조

SnowLib과 같은 구조입니다. 의존 방향은 `api ← core ← mappings ← plugin`입니다.

| 모듈 | 역할 |
|---|---|
| `darkforest-api` | 애드온이 사용하는 공개 인터페이스, 값 record, 이벤트. Maven Central에 배포 |
| `darkforest-core` | `DarkforestImpl`과 모든 기능 구현. Spigot API와 SnowLib API로만 컴파일해 Paper 전용 API를 쓰면 빌드가 실패함 |
| `mappings:platform:{paper,folia,spigot}` | 플랫폼마다 다른 API를 `PlatformBridge` 하나로 맞춘 구현 |
| `mappings:version:v*` | 서버 내부 클래스가 필요한 이름표 패킷 처리 |
| `darkforest-plugin` | 플러그인 main, 모듈을 순서대로 시작하는 `bootstrap`, 기본 설정과 텍스처, 통합 JAR |

SnowLib에 맡긴 기능은 메시지(`SnowText`), 아이템(`SnowItem`), 창(`SnowGui`), 명령어(`Commands`), 설정(`SnowConfig`), 작업 예약(`SnowScheduler`), 이벤트 구독(`SnowEvents`), 리소스팩(`ItemTexture`, `GuiTexture`, `PluginPack`), 게임 데이터 조회(`GameLookup`), 서버 버전과 플랫폼 감지입니다. `core/platform`에는 SnowLib이 제공하지 않는 기능만 있습니다.

### 새 Minecraft 버전의 이름표 모듈 추가

`gradle.properties`에 Paper 개발 번들 버전을 추가한 뒤 실행합니다. `mappings/version` 아래 모듈은 자동으로 포함됩니다.

```bash
./gradlew newVersion -Pid=v26_5 -Pfrom=v26_4 -Psince=26.5 -Pbundle=paperBundle26_5 -Pjava=25
```

생성된 `NameTagPackets`에서 달라진 서버 내부 API를 수정하고 `.github/workflows/build.yml`의 서버 목록에도 추가하세요.

## 개발 및 검증

JDK 21과 JDK 25가 필요합니다.

| 명령 | 설명 |
|---|---|
| `./gradlew build` | 전체 테스트와 통합 JAR 빌드. 결과는 `darkforest-plugin/build/libs/` |
| `./gradlew :darkforest-api:javadoc` | API 문서 생성. 주석이 깨져 있으면 실패 |
| `./gradlew runServer -Pmc=1.21.11` | Paper 테스트 서버. SnowLibrary도 자동으로 받음 |
| `./gradlew runFolia -Pmc=26.3` | Folia 테스트 서버 |
| `./gradlew :darkforest-api:publishToMavenLocal` | API를 로컬 Maven 저장소에 게시 |
| `./gradlew resolveAndLockAll --write-locks --no-configuration-cache` | 의존성을 바꾼 뒤 `gradle.lockfile` 갱신 |

테스트 서버는 `.server/` 아래에 버전별로 따로 보관됩니다.

`build.yml`은 푸시와 PR마다 전체 테스트를 실행하고, 만든 JAR을 Paper 8개 버전, Folia 2개 버전, Spigot 2개 버전에서 실제로 켜 시작 결과와 설정 다시 읽기를 확인합니다. 로그인, 전투, 창 조작은 검사하지 않습니다.

## 배포

`v1.0.0` 같은 태그를 푸시하면 `release.yml`이 모든 검사를 통과한 뒤 다음을 실행합니다. 버전은 태그에서 가져오므로 `gradle.properties`를 고칠 필요가 없습니다.

```bash
git tag v1.0.0
git push origin v1.0.0
```

1. `Darkforest-1.0.0.jar`를 첨부한 GitHub 릴리스를 만듭니다. `v1.1.0-beta.1`처럼 뒤에 이름이 붙으면 시험판으로 표시합니다.
2. `io.github.snow1026:darkforest-api:1.0.0`을 서명해 Maven Central에 배포합니다.

처음 한 번은 [Central Portal](https://central.sonatype.com)에서 `io.github.snow1026` namespace를 인증하고 저장소의 **Settings → Secrets and variables → Actions**에 다음 값을 등록해야 합니다.

| Secret | 값 |
|---|---|
| `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD` | Central Portal에서 만든 사용자 토큰 |
| `SIGNING_IN_MEMORY_KEY` | `gpg --armor --export-secret-keys <키 ID>`의 출력 전체 |
| `SIGNING_IN_MEMORY_KEY_ID` | 키 ID의 마지막 8자리 |
| `SIGNING_IN_MEMORY_KEY_PASSWORD` | 키의 비밀번호 |

값이 없으면 GitHub 릴리스는 만들어지고 Maven Central 배포만 실패합니다. 등록한 뒤 Actions 화면에서 실패한 작업만 다시 실행하면 됩니다.

## 라이선스

[Apache License 2.0](LICENSE)
