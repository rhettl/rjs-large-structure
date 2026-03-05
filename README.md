# rjs-large-structure

A Minecraft library for capturing and placing structures that are too large for a single `.nbt` file. It splits a region into a configurable grid of pieces on capture, and reassembles them on placement.

## How it works

A large structure named `mymod:castle` is stored as a directory of piece files:

```
world/generated/mymod/structures/rjs-large/castle/
  0_0_0.nbt   0_0_1.nbt   0_0_2.nbt
  1_0_0.nbt   1_0_1.nbt   1_0_2.nbt
  ...
```

Each piece is a standard `.nbt` structure file — the library manages the grid coordinates so you never have to.

---

## Setup

### 1. Add the dependency

The library ships as a plain JAR using Mojang mappings. Add it as a `compileOnly` dependency so it is not bundled twice (your mod already has Minecraft on the classpath at runtime).

**Fabric (build.gradle.kts)**
```kotlin
dependencies {
    modImplementation(files("libs/rjs-large-structure-1.0.0+mc1.21.1.jar")) {
        isTransitive = false   // tell Loom not to remap — already Mojang-named
    }
}
```

**NeoForge (build.gradle.kts)**
```kotlin
dependencies {
    implementation(files("libs/rjs-large-structure-1.0.0+mc1.21.1.jar"))
}
```

### 2. Implement the two interfaces

The library has no Minecraft dependency at compile time. You provide two implementations that bridge the gap:

| Interface | What you implement |
|---|---|
| `TemplateSource` | Calls `server.getStructureManager().listTemplates()` so the library can discover all structure files |
| `WorldOperations` | Calls `StructureTemplate.fillFromWorld()` (capture) and `placeInWorld()` (place) |

Copy the appropriate files from `examples/fabric/` or `examples/neoforge/` into your mod and adapt as needed. They are heavily commented.

### 3. Construct `StructureLib` on server start

```java
StructureLib lib = new StructureLib(
    server.getWorldPath(LevelResource.ROOT).resolve("generated"),
    server::execute,           // schedules work on the main server tick thread
    new MyTemplateSource(server),
    new MyWorldOperations(server)
);
```

The `examples/` directory contains complete wiring examples showing where to do this for each loader:
- `examples/fabric/FabricStructureLibSetup.java`
- `examples/neoforge/NeoForgeStructureLibSetup.java`

---

## Basic usage

All operations return `CompletableFuture`. They are non-blocking — work is scheduled internally and the future completes when done.

### Place a large structure

```java
lib.large().place(
    new int[]{100, 64, 200},   // origin corner [x, y, z]
    "mymod:castle"             // namespace:name
).thenRun(() -> {
    // Called when all pieces have been placed.
    // Note: this runs on a completion thread, not the server tick thread.
    // If you need to do further world interaction here, dispatch back via server.execute().
    System.out.println("Castle placed!");
}).exceptionally(err -> {
    // Called if any piece failed to place.
    System.err.println("Placement failed: " + err.getMessage());
    return null;
});
```

### Place with options

```java
PlaceOptions opts = PlaceOptions.defaults()
    .rotation(90)                       // 0, 90, 180, or 270
    .centered(true)                     // treat the position as the structure's centre
    .dimension("minecraft:the_nether"); // defaults to minecraft:overworld

lib.large().place(new int[]{0, 64, 0}, "mymod:castle", opts)
   .thenRun(() -> System.out.println("Done!"));
```

### Capture a large region

```java
int[] corner1 = new int[]{100, 60, 200};
int[] corner2 = new int[]{300, 120, 400};  // corners can be in any order

lib.large().capture(corner1, corner2, "mymod:castle")
   .thenRun(() -> System.out.println("Captured!"));
```

The default piece size is 48×48×48. To use a different size:

```java
CaptureOptions opts = CaptureOptions.defaults()
    .pieceSize(PieceSize.of(64))               // cubic pieces
    .dimension("minecraft:overworld");

lib.large().capture(corner1, corner2, "mymod:castle", opts)
   .thenRun(() -> System.out.println("Captured with 64-block pieces!"));
```

### Single-file structures

For structures that fit in one file, use `lib.structure()` instead:

```java
lib.structure().place(
    new int[]{0, 64, 0},
    "mymod:small_house",
    "minecraft:overworld"
).thenRun(() -> System.out.println("Placed!"));

lib.structure().capture(
    new int[]{0, 60, 0},
    new int[]{16, 80, 16},
    "mymod:small_house",
    "minecraft:overworld"
).thenRun(() -> System.out.println("Captured!"));
```

---

## Chaining operations

`CompletableFuture` chains let you sequence operations cleanly:

```java
// Capture, then immediately place the result somewhere else
lib.large().capture(corner1, corner2, "mymod:castle")
   .thenCompose(v ->
       lib.large().place(new int[]{500, 64, 500}, "mymod:castle")
   )
   .thenRun(() -> System.out.println("Capture + place complete"))
   .exceptionally(err -> {
       System.err.println("Something failed: " + err.getMessage());
       return null;
   });
```

```java
// List all large structures, then place the first one found
lib.large().list().thenCompose(names -> {
    if (names.isEmpty()) return CompletableFuture.completedFuture(null);
    String first = names.get(0);
    System.out.println("Placing: " + first);
    return lib.large().place(new int[]{0, 64, 0}, first);
}).thenRun(() -> System.out.println("Done"));
```

---

## Filesystem layout

| Path | Contents |
|---|---|
| `world/generated/<ns>/structures/rjs-large/<name>/0_0_0.nbt` | Origin piece — also holds `metadata.requires[]` |
| `world/generated/<ns>/structures/rjs-large/<name>/X_Y_Z.nbt` | All other pieces |
| `world/backups/structures/rjs-large/<name>.<timestamp>/` | Automatic directory backup created before each capture or remove |
| `world/generated/<ns>/structures/<name>.nbt` | Single-file structures (used by `lib.structure()`) |
| `world/backups/structures/<ns>/<name>.<timestamp>.nbt` | Single-file backups |

Backups are created automatically before any destructive operation. The 5 most recent backups are kept; older ones are pruned.
