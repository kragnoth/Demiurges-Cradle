# Build notes: fixes needed to get `./gradlew build` working

Verified against the user's real build. Check these first if the build breaks again.

1. **`localRuntime` does not exist in this ModDevGradle setup.**
   Error: `Could not find method localRuntime() for arguments [file collection]` (build.gradle, dependencies block).
   Fix: use `runtimeOnly` for the Thaumaturge jar, Lithostitched and Curios. They still reach the dev client
   but are not packed into the addon jar. `compileOnly` for the Thaumaturge jar stays.

2. **jspecify `@Nullable` cannot precede a qualified type.**
   Error: `scoping construct cannot be annotated with type-use annotation` (Overlay.java, `hexAt`).
   Fix: put the annotation inside the name: `HexGrid.@Nullable Hex`, not `@Nullable HexGrid.Hex`.
   Applies to any nested/qualified type (`Outer.Inner`). Simple names like `@Nullable Ghost` are fine.

3. **The Thaumaturge jar filename includes `NeoForge`.**
   The real file is `thaumaturge-1.21.1-NeoForge-1.1.1.jar`, not `thaumaturge-1.1.1.jar`.
   Put it in `libs/` and set `thaumaturge_jar=libs/thaumaturge-1.21.1-NeoForge-1.1.1.jar` in gradle.properties.
   The jar is not included in this zip.

Build: `./gradlew build` from the project root.

4. **The addon is no longer client-only.** Deconstruction Table automation runs server-side, so the entrypoint
   registers a COMMON config and a capability listener on every dist, and the neoforge/minecraft dependency
   entries in neoforge.mods.toml use `side = "BOTH"`. Install on the server as well as clients.
