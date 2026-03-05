plugins {
    id("dev.architectury.loom") version "1.9-SNAPSHOT"
    `maven-publish`
}

val libVersion: String by project
val minecraftVersion: String by project
val versionSuffix: String = findProperty("versionSuffix")?.toString() ?: ""

// No suffix  → "1.0.0+mc1.21.1"          (stable release, tagged publish)
// -SNAPSHOT  → "1.0.0-SNAPSHOT+mc1.21.1"  (CI snapshot, every master push)
version = if (versionSuffix.isNotEmpty()) "$libVersion-$versionSuffix+mc$minecraftVersion"
          else "$libVersion+mc$minecraftVersion"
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

    testImplementation("org.junit.jupiter:junit-jupiter-api:5.10.0")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.0")
}

tasks.test {
    useJUnitPlatform()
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
    test {
        java.srcDirs("src/test/java")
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

tasks.named<Jar>("sourcesJar") {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.javadoc {
    destinationDir = file("javadocs")
    (options as StandardJavadocDocletOptions).apply {
        windowTitle = "rjs-large-structure ${project.version}"
        docTitle = "rjs-large-structure ${project.version}"
        links("https://docs.oracle.com/en/java/javase/21/docs/api/")
        addStringOption("Xdoclint:none", "-quiet")
    }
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
