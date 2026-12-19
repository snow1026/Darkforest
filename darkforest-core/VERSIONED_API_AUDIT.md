# Core Paper API adapter audit

This document records which Paper operations now cross the `darkforest-api` adapter boundary and which related calls intentionally remain in core. It describes source structure, not proof of runtime compatibility.

## Adapterized operations

| API contract | Core use | Paper implementation |
|---|---|---|
| `enchant.adapter.EnchantAdapter` | Registry enumeration, key resolution, applicability checks in `enchant/Enchant.java` | `mappings/.../mappings/enchant/PaperEnchantAdapter.java` |
| `registry.adapter.RegistryAdapter` | Material/attribute/sound/particle keys and game-rule lookup | `mappings/.../mappings/registry/PaperRegistryAdapter.java` |
| `item.adapter.ItemAdapter` | Custom model data, item model, glint override and trident stack access | `mappings/.../mappings/item/PaperItemAdapter.java` |
| `text.adapter.TextAdapter` | Adventure/legacy metadata, inventory titles, player presentation, teleport and sound | `mappings/.../mappings/text/PaperTextAdapter.java` |
| `avatar.adapter.AvatarAdapter` | Mannequin profile attachment and version-tolerant pose setting | `mappings/.../mappings/avatar/PaperAvatarAdapter.java` |
| `attribute.adapter.AttributeAdapter` | Attribute lookup/keys, modifier updates and default item modifiers | `mappings/.../mappings/attribute/PaperAttributeAdapter.java` |
| `pack.adapter.PackFormatAdapter` | Default resource-pack formats and supported ranges | `mappings/.../mappings/pack/PaperPackFormatAdapter.java` |
| `nametag.adapter.NameTagAdapter` | NMS channel and packet types for name-tag rewriting | `mappings/v*/.../mappings/v*/PaperNameTagAdapter.java` |

`PaperAdapterRegistry` loads one version descriptor at startup and checks every implementation's version. Public adapter contracts are in API domain packages, not under `io.github.lumpq.darkforest.mappings`; feature implementations are grouped by domain in the common `mappings` source tree, while version-specific NMS code is grouped below each `v*` project.

## Remaining core calls to review

- `avatar/AvatarManager.java` still creates/updates player profiles and configures mannequin equipment/health/spawning. Profile and the remaining mannequin operations are stable Bukkit/Paper APIs in the current matrix, but should move behind dedicated adapter methods if those signatures/semantics diverge.
- `auth/AuthService.java` still performs profile lookup/update and whitelist operations. Persistence and account policy are intentionally server-independent; login/profile behavior requires smoke coverage on the supported Paper generations.
- `scheduler/Schedular.java` calls Paper's Bukkit scheduler directly; no Folia-specific scheduling path remains. Scheduler semantics and async-to-main-thread transitions need runtime coverage if the implementation changes.
- `enhance/lore/VanillaRenderer.java` recreates vanilla attribute tooltips. Default equipment modifiers now come from `AttributeAdapter`, while custom item metadata and localization keys remain in core and need regression tests if vanilla tooltip semantics change.
- `common/Feedback.java` and effect skills issue particle/sound effects through stable Bukkit world APIs after registry lookup. These are not version-discovery paths; move them only if a supported API signature or behavior differs.
- Optional compatibility reflection remains for integrations/capabilities such as Vault, tooltip hiding and active-item clearing; it is not used to select Minecraft versions.

## Build and compatibility notes

- `darkforest-core` has no direct `net.minecraft` or CraftBukkit imports. Version-specific NMS implementation is isolated in `mappings:v*`.
- Version detection uses `Bukkit.getMinecraftVersion()` and descriptor resources under `META-INF/darkforest/adapters/`. All version projects use Paperweight `paperDevBundle` dependencies.
- Paper does not publish a 26.1 dev bundle, so `mappings:v26_1` targets the published 26.1.1 bundle. The smoke matrix tests 26.1.1 and 26.1.2 separately.
- 1.21.x mappings use JDK 24, 26.x mappings and core use JDK 25, and all plugin classes target Java 21.
- Packet entry copying still uses reflection, but that code is now inside `mappings`' nametag package, not the public API artifact.
- The 8-version smoke workflow exists; it must run in CI or on real servers to verify startup and provider selection. API tests and local Paperweight compilation alone do not prove gameplay compatibility.
