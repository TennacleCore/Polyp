plugins {
    `java-library`
    id("com.vanniktech.maven.publish")
}

description = "Vanilla-format loot tables for Polyp: tables, conditions and functions as code, picked by JSON"
group = "io.github.term4"
version = rootProject.version
java.toolchain.languageVersion = JavaLanguageVersion.of(25)

mavenPublishing {
    coordinates(group.toString(), "polyp-loot", version.toString())
    publishToMavenCentral()
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }

    pom {
        name = "polyp-loot"
        description = project.description
        url = "https://github.com/TennacleCore/Polyp"

        licenses {
            license {
                name = "MIT License"
                url = "https://opensource.org/licenses/MIT"
                distribution = "repo"
            }
        }

        developers {
            developer {
                name = "Term4"
                id = "Term4"
                email = "gptkc2003@gmail.com"
                url = "https://github.com/Term4"
            }
        }

        scm {
            url = "https://github.com/TennacleCore/Polyp"
            connection = "scm:git:git://github.com/TennacleCore/Polyp.git"
            developerConnection = "scm:git:ssh://git@github.com/TennacleCore/Polyp.git"
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":core"))
    val minestomVersion = "2026.12.17a-26.4.1"
    val junitVersion = "6.1.3"
    compileOnly("net.minestom:minestom:$minestomVersion")
    compileOnly("org.slf4j:slf4j-api:2.0.18")

    testImplementation("net.minestom:minestom:$minestomVersion")
    testImplementation("org.tinylog:tinylog-api:2.8.1")
    testImplementation("org.tinylog:tinylog-impl:2.8.1")
    testImplementation("org.tinylog:slf4j-tinylog:2.8.1")
    testImplementation("org.junit.jupiter:junit-jupiter-api:$junitVersion")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:$junitVersion")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:$junitVersion")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("minestom.inside-test", "true")
    providers.gradleProperty("vanillaData").orNull?.let { systemProperty("polyp.vanilla-data", it) }
}
