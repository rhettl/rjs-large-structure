# large-structure-nbt Library — Session Plan

> Started: 2026-03-04
> Source project: RhettJS (Minecraft mod, `/Users/rhett/JavaProjects/RhettJS`)
> Library location (temp): `.tmp/large-nbt/` inside RhettJS
> Goal: Extract and publish a standalone, loader-agnostic Minecraft library for multi-piece NBT structure management

---

## Why not a rewrite from scratch?

The existing Kotlin implementation in RhettJS is the single source of truth for correct behavior.
It encodes solved problems: grid remainder math, `0_0_0.nbt` metadata timing, backup pruning
order, `structureManager` vs direct file paths for listing, centering offset calculation, etc.
Translating from working Kotlin to Java preserves all of that knowledge rather than
re-discovering it. This is a **translation**, not a redesign.

---

## Scope: Three layers in the library

These build on each other and all belong in the library:

### 1. `NbtConversion` (no MC deps beyond `net.minecraft.nbt.*`)
Serialization between Minecraft's `CompoundTag` format and plain Java models.
Source: `NbtConversionUtils.kt`

- `parseStructureNbt(CompoundTag)` → `StructureData`
- `createStructureNbt(StructureData)` → `CompoundTag`
- `convertNbtTagToMap(Tag)` → `Object` (nested Map/List/primitives)
- `convertMapToNbtTag(Map)` → `CompoundTag`

### 2. `StructureNbt` (single .nbt file operations)
Foundation layer. Everything `LargeStructureNbt` delegates piece-level ops to.
Source: `StructureNbtManager.kt` + `operations/StructureNbtCore|Capture|Blocks|Backup.kt`

| Method | Description |
|--------|-------------|
| `exists(name)` | Check if a .nbt file exists |
| `list(namespace?)` | List all structures (excludes rjs-large pieces) |
| `listGenerated(namespace?)` | List only world/generated/ structures |
| `load(name)` | Read .nbt → StructureData |
| `save(name, data)` | Write StructureData → .nbt |
| `remove(name)` | Delete .nbt file |
| `capture(pos1, pos2, name, dim, opts)` | Copy blocks from world → .nbt |
| `place(pos, name, dim, opts)` | Place .nbt into world |
| `getSize(name)` | Read size without full load |
| `blocksList(name)` | Map of blockId → count |
| `blocksNamespaces(name)` | List of non-minecraft namespaces in palette |
| `blocksReplace(name, map)` | Replace block IDs in palette |
| `listBackups(name)` | List backup timestamps |
| `restoreBackup(name, timestamp?)` | Restore from backup |

### 3. `LargeStructureNbt` (multi-piece grid orchestration)
Built on top of `StructureNbt`. Splits large regions into `X_Y_Z.nbt` grids.
Source: `LargeStructureNbtManager.kt` + `large/LargeStructureNbtCore|Capture|Backup.kt`

| Method | Description |
|--------|-------------|
| `capture(pos1, pos2, name, opts)` | Split region into grid pieces, write all |
| `place(pos, name, opts)` | Reassemble and place all pieces |
| `list(namespace?)` | List large structures (deduplicates pieces) |
| `remove(name)` | Delete entire piece directory |
| `getSize(name)` | Calculate total bounding box from piece grid |
| `blocksReplace(name, map)` | Replace blocks across all pieces, update metadata |
| `listBackups(name)` | List directory-level backups |
| `restoreBackup(name, timestamp?)` | Restore all pieces from a backup |

### Out of scope (stays in RhettJS)
- **`NBTAPI`** — GraalVM JS in-memory manipulation (`NBT.compound()`, `NBT.get()` etc.). No filesystem involvement, fully GraalVM-dependent.
- **`WorldgenStructureManager`** — Minecraft worldgen (villages, temples, jigsaw). Unrelated.

---

## File layout in the source (RhettJS reference files)

```
common/src/main/kotlin/com/rhett/rhettjs/structure/
├── StructureNbtManager.kt                  → StructureNbt entry point
├── LargeStructureNbtManager.kt             → LargeStructureNbt entry point
├── operations/
│   ├── StructureNbtCore.kt                 → exists, list, load, save, remove, getSize
│   ├── StructureNbtCapture.kt              → capture, place
│   ├── StructureNbtBlocks.kt               → blocksList, blocksNamespaces, blocksReplace
│   └── StructureNbtBackup.kt               → listBackups, restoreBackup (single file)
├── large/
│   ├── LargeStructureNbtCore.kt            → list, remove, getSize, blocksReplace + metadata scan
│   ├── LargeStructureNbtCapture.kt         → capture (grid split), place (grid reassemble)
│   └── LargeStructureNbtBackup.kt          → listBackups, restoreBackup (directory-level)
├── models/
│   └── StructureData.kt                    → StructureData, StructureSize, StructureEntity
└── utils/
    ├── NbtConversionUtils.kt               → parseStructureNbt, createStructureNbt, convertNbtTagToMap
    └── StructureNbtUtils.kt                → path helpers, name parsing, validation
```

---

## What's already in the library repo (current state — Kotlin skeleton)

The `.tmp/large-nbt/` directory has a working Kotlin skeleton covering only the
`LargeStructureNbt` layer. It is intentionally incomplete and will be replaced by the
full Java implementation. Do not build on the Kotlin code — start fresh in Java.

Files present (Kotlin, to be discarded):
- `api/StructurePieceOps.kt` — interface + PieceSize, TemplateLocation, TemplateSource
- `backup/LargeStructureBackup.kt`
- `capture/LargeStructureCapture.kt`
- `core/LargeStructureCore.kt`
- `utils/RotationHelper.kt`
- `utils/StructurePathUtils.kt`
- `LargeStructureLib.kt`

---

## Next session TODO

### 1. Wipe Kotlin source, set up Java package structure
Delete all `.kt` files. New package root: `com.rhett.largenbt`

Proposed Java package layout:
```
com.rhett.largenbt/
├── api/
│   ├── StructureData.java          (record: size, blocks, entities, metadata)
│   ├── StructureSize.java          (record: x, y, z)
│   ├── StructureBlock.java         (record: x, y, z, name, properties, blockEntityData)
│   ├── StructureEntity.java        (record: blockPos, pos, nbtData)
│   ├── TemplateLocation.java       (record: namespace, path)
│   ├── TemplateSource.java         (@FunctionalInterface)
│   └── PieceSize.java              (record: x, y, z)
├── nbt/
│   └── NbtConversion.java          (static helpers: parse/create CompoundTag ↔ StructureData)
├── structure/
│   ├── StructureLib.java           (entry point, wraps StructureNbt + LargeStructureNbt)
│   ├── StructureNbt.java           (single .nbt operations)
│   └── LargeStructureNbt.java      (multi-piece grid operations)
├── internal/
│   ├── StructureBackup.java        (single-file backup/restore)
│   ├── LargeStructureBackup.java   (directory-level backup/restore)
│   ├── StructurePaths.java         (path constants + helpers)
│   └── RotationHelper.java         (pure grid position math)
└── (tests in src/test/java/...)
```

### 2. Convert to Java
- Use Java records for all data models (Java 21)
- Use `@FunctionalInterface` for `TemplateSource`
- `java.util.concurrent.Executor` for server thread dispatch
- `CompletableFuture<T>` throughout (already Java-native)
- `java.util.logging.Logger` for debug output (zero extra deps)
- `java.nio.file.*` for all file I/O
- Keep `net.minecraft.nbt.*` as `compileOnly` (via Architectury Loom)

### 3. Add tests
- Unit tests for `RotationHelper` (pure math, no MC needed)
- Unit tests for `StructurePaths` (pure path logic, no MC needed)
- Unit tests for `NbtConversion` (needs MC NBT types — use compileOnly MC in test scope)
- Integration tests for `StructureNbt` and `LargeStructureNbt` (mock the executor + templateSource)
- Framework: JUnit 5 (standard, available via mavenCentral)

### 4. Add GitHub Actions workflow
- `.github/workflows/publish.yml` — build + publish to GitHub Packages on tag push
- `.github/workflows/ci.yml` — run tests on every PR / push to main
- Trigger: `on: push: tags: ['v*']` for publish

### 5. API review pass
Before finalizing, review the full public API surface for simplification opportunities now
that it's decoupled from the GraalVM/JavaScript context:
- Are all methods on `StructureNbt` needed in the library, or are some JS-specific?
- Should `StructureData` expose a richer API or stay as a plain record?
- Should capture/place options use a builder pattern for Java ergonomics?
- Is `blocksReplace` the right abstraction or should palette manipulation be more general?
- Should `NbtConversion` be public API or internal only?

---

## Key architectural decisions (already settled)

| Decision | Choice | Reason |
|----------|--------|--------|
| Build plugin | Architectury Loom | Best multi-loader support, handles MC deps |
| MC dependency | `compileOnly` Mojang mappings | Not bundled; consumers already have MC |
| Publish format | Mojang-named JAR (remapJar disabled) | Works for both NeoForge (native) and Fabric (with `loom.remapClasspath=false`) |
| Kotlin stdlib | None — Java only | Zero extra runtime deps for consumers |
| Loader coupling | None | Only `net.minecraft.nbt.*` + injected executor/templateSource |
| Architectury runtime | None | Only Architectury Loom as build plugin |
| Server abstraction | `java.util.concurrent.Executor` | Standard Java, SAM-compatible |
| Template listing | `TemplateSource` `@FunctionalInterface` | Avoids exposing `ResourceLocation` or `MinecraftServer` |

---

## Filesystem conventions (baked into the library)

```
world/
└── generated/
    └── <namespace>/
        └── structures/
            ├── <name>.nbt                          ← StructureNbt
            └── rjs-large/
                └── <name>/
                    ├── 0_0_0.nbt                   ← origin piece + metadata.requires[]
                    ├── 1_0_0.nbt
                    └── X_Y_Z.nbt ...               ← LargeStructureNbt pieces

└── backups/
    └── structures/
        ├── <name>.<timestamp>.nbt                  ← StructureNbt single-file backup
        └── rjs-large/
            └── <name>.<timestamp>/                 ← LargeStructureNbt directory backup
                └── X_Y_Z.nbt ...
```

Default piece size: **48×48×48 blocks**
Grid naming: `X_Y_Z` where X/Y/Z are 0-indexed grid coordinates
Timestamp format: `yyyy-MM-dd_HH-mm-ss`
Backup retention: 5 most recent per structure
Metadata: stored in `0_0_0.nbt` under `metadata.requires[]` — list of non-minecraft namespaces found in all piece palettes

---

## Consumer usage (target API, subject to review)

```java
// Java consumer (no Kotlin runtime needed)
StructureLib lib = new StructureLib(
    server.getWorldPath(LevelResource.ROOT).resolve("generated"),
    runnable -> server.execute(runnable),
    () -> server.getStructureManager().listTemplates()
            .map(loc -> new TemplateLocation(loc.getNamespace(), loc.getPath()))
            .collect(Collectors.toList())
);

// Single structure
lib.structure().capture(new int[]{x1,y1,z1}, new int[]{x2,y2,z2}, "minecraft:castle", "minecraft:overworld");
lib.structure().place(new int[]{x,y,z}, "minecraft:castle");

// Large structure
lib.large().capture(new int[]{x1,y1,z1}, new int[]{x2,y2,z2}, "minecraft:bigcastle");
lib.large().place(new int[]{x,y,z}, "minecraft:bigcastle", new PlaceOptions().centered(true));
```
