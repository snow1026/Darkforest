# darkforest-api

This module provides one compile-time entry point for add-ons. It owns the public `EnhanceApi` and `EnchantApi` facades, the stable `DarkforestApi` contract, and the extension types, events, and cost contracts used by add-ons. Enhancement access is exposed only through `EnhanceApi` and `DarkforestApi.enhance()`.

The facades delegate to internal engines in `darkforest-core`; the published API has no core or shared-module dependency. The Paper API remains a separate compile-only server dependency because Bukkit/Paper types appear in public method signatures. Domain adapter contracts and the version-descriptor registry are in this artifact under packages such as `enchant.adapter`, `item.adapter`, and `nametag.adapter`; Paper implementations and NMS classes are bundled by the plugin, not published as API dependencies. At runtime, install the Darkforest plugin JAR; do not package the API or core classes inside the add-on JAR.

## Maven Central

The release workflow publishes the standalone API as `io.github.snow1026:darkforest-api`:

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    compileOnly("io.github.snow1026:darkforest-api:<version>")
}
```

If the add-on build does not already provide the target Bukkit/Paper API on its compile classpath, add the Paper repository and a matching `paper-api` `compileOnly` dependency. Maven Central credentials are not needed to consume the published API. To publish a release, configure the Central Portal namespace and GPG/Central Portal secrets documented in the root [README](../README.md). Declare `depend: [Darkforest]` in the add-on's `plugin.yml` so the runtime API is available before the add-on enables.