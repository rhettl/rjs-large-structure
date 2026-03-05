plugins {
    id("dev.architectury.loom") version "1.9-SNAPSHOT"
    `maven-publish`
}

val libVersion: String by project
val minecraftVersion: String by project

version = "$libVersion+mc$minecraftVersion"
group = "com.rhett.rhettjs"

repositories {
    mavenCentral()
    maven("https://maven.architectury.dev/")
}

dependencies {
    // Minecraft is compileOnly — NOT bundled.
    // Consumers already have MC on their classpath at runtime.
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    // No Fabric API, no NeoForge API, no Architectury runtime — vanilla MC only.
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
    withSourcesJar()
}

sourceSets {
    main {
        java.srcDirs("src/main/java")
    }
}

// Publish Mojang-named bytecode directly (no Intermediary remapping).
// - NeoForge consumers: works out of the box (NeoForge uses Mojang mappings).
// - Fabric Loom consumers: mark the dependency with `loom.remapClasspath = false`
//   or use `implementation(...) { isTransitive = false }` + handle in their own remap.
tasks.remapJar {
    enabled = false
}

tasks.jar {
    archiveBaseName.set("rjs-large-structure")
    archiveClassifier.set("")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            groupId = "com.rhett.rhettjs"
            artifactId = "rjs-large-structure"
            version = project.version.toString()

            artifact(tasks.jar)
            artifact(tasks.named("sourcesJar"))

            pom {
                name.set("rjs-large-structure")
                description.set("Library for capturing and placing large multi-piece Minecraft NBT structures")
                url.set("https://github.com/rhettl/rjs-large-structure")
                licenses {
                    license { name.set("MIT") }
                }
            }
        }
    }

    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/rhettl/rjs-large-structure")
            credentials {
                username = System.getenv("GITHUB_ACTOR") ?: ""
                password = System.getenv("GITHUB_TOKEN") ?: ""
            }
        }
    }
}
