plugins {
    id("com.gradleup.shadow") version "9.2.2" apply false
}

allprojects {
    group = "br.com.laboon.party"
    version = "1.0.0"
}

subprojects {
    apply(plugin = "java")

    repositories {
        // laboon-core / laboon-bukkit / laboon-game publicados localmente (./gradlew publishToMavenLocal no Laboon)
        mavenLocal()
        mavenCentral()
        maven {
            name = "papermc"
            url = uri("https://repo.papermc.io/repository/maven-public/")
        }
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        jvmArgs("-XX:+EnableDynamicAgentLoading")
        maxHeapSize = "2g"
    }
}
