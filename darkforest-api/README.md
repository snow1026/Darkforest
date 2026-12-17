# darkforest-api

This module provides one compile-time entry point for add-ons. It owns the public `ForceApi` and `EnchantApi` facades, the stable `DarkforestApi` contract, and re-exports the existing core extension types, events, and cost contracts for compatibility.

The facades delegate to internal engines in `darkforest-core`; their existing package names and public method signatures are preserved. `darkforest-api` exposes core as an API dependency because those legacy signatures refer to core-owned extension types. The Paper API is still a separate compile-only dependency for add-ons because Bukkit/Paper types appear in public method signatures. At runtime, install the Darkforest plugin JAR; do not package the API or core classes inside the add-on JAR.

## GitHub Packages

The GitHub Release workflow publishes `darkforest-api`, `darkforest-core`, and `darkforest-common` at the same release version. Use the API artifact as a compile-only dependency; its POM brings in the required Darkforest compile-time artifacts transitively.

```kotlin
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/snow1026/Darkforest")
    }
}

dependencies {
    compileOnly("io.github.lumpq:darkforest-api:<version>")
    compileOnly("io.papermc.paper:paper-api:<server-api-version>")
}
```

GitHub Packages credentials may be required to resolve the package; see the root [README](../README.md) for credential and add-on setup instructions. Declare `depend: [Darkforest]` in the add-on's `plugin.yml` so the runtime API is available before the add-on enables.