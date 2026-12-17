# Paper NMS mappings

## Current state

The concrete mapping use case is renaming outgoing player-info and scoreboard-team packet entries for registered Unicode usernames. `mappings` defines the resolver and adapter SPI, exact-version `PaperMappingRegistry`, shared reflective packet rewriter, and Netty channel lifecycle. Versioned Paperweight modules register one provider per server build; the plugin artifact includes only the provider matching its target version.

The core and adapter modules compile against these Paper development bundles. Runtime behavior has not yet been smoke-tested on servers, so compilation is not a claim of fully verified server compatibility.

## Build outputs

Run `.\gradlew.bat :darkforest-plugin:assemble` to create the default 26.4 artifact and the versioned artifacts in `darkforest-plugin/build/libs`.

| Minecraft | Paperweight bundle | Artifact classifier |
|---|---|---|
| 1.21.11 | `1.21.11-R0.1-SNAPSHOT` | `paper-1.21.11` |
| 26.1.1 | `26.1.1.build.+` (currently alpha) | `paper-26.1.1` |
| 26.1.2 | `26.1.2.build.+` | `paper-26.1.2` |
| 26.2 | `26.2.build.+` | `paper-26.2` |
| 26.3 | `26.3.build.+` | `paper-26.3` |
| 26.4 | `26.4.build.+` (currently alpha) | `paper-26.4` |

## Runtime limitations

- The common bridge reflectively accesses Paper's player connection and the Mojang-mapped player-info/team packet shapes; version modules provide exact-version selection but do not expose NMS types to the core.
- Unknown packet layouts are passed through unchanged. Confirm profile property/skin preservation, tab-list names, scoreboard teams, player join/quit cleanup, and plugin disable on each server before production use.
- `plugin.yml` uses API minimum `1.21`, while each build artifact's core and mapping provider are compiled against its listed dev bundle.
- The `darkforest-api` module still re-exports `darkforest-core` to preserve existing add-on signatures; independent extraction of the static API facade remains future work.

## Platform artifacts and runtime limits

```text
darkforest-api
    ↑
darkforest-core (shared Bukkit-compatible feature source)
    ↑
darkforest-plugin (Paper, Spigot 1.21.11, Folia 1.21.11 artifacts)
    ↑
mappings/paper/<minecraft-version> (exact-version provider)

darkforest-common (pure calculation classes; extraction in progress)
```

- `darkforest-common` contains selected platform-neutral calculations; its sources still reside under the legacy core source tree pending physical relocation.
- Spigot replaces Paper Mannequin avatars with ArmorStands and uses Bukkit player/list display-name fallbacks. Player skins and Paper packet-based nametag rewriting are not provided by the Spigot artifact.
- The Folia variant uses reflective global, region, entity, and async schedulers and is declared `folia-supported`; behavior still requires live Folia server smoke tests, including reload and multi-region interactions.
- Build the separate Spigot and Folia JARs with `:darkforest-plugin:spigotJar` and `:darkforest-plugin:foliaJar`. These artifacts compile against Spigot/Folia 1.21.11 APIs; compatibility of bundled Adventure libraries and add-on plugins must be checked on target servers.
