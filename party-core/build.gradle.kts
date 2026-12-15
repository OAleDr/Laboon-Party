plugins {
    id("com.gradleup.shadow")
}

val paperApiVersion: String by project
val laboonVersion: String by project
val laboonGameVersion: String by project

/*
 * O laboon-bukkit publicado é o JAR do shadow (embute laboon-core, Adventure 4.17, Jedis...). Essas cópias ficariam à
 * frente do Adventure da Paper no classpath e quebram a compilação/os testes; usamos dele só br/com/laboon/bukkit
 * (o mesmo arranjo do Hide and Seek e do Battle Royale).
 */
val laboonBukkitJar: Configuration by configurations.creating { isTransitive = false }

val laboonBukkitApi = tasks.register<Jar>("laboonBukkitApi") {
    description = "Classes do laboon-bukkit sem as bibliotecas embutidas pelo shadow."
    destinationDirectory.set(layout.buildDirectory.dir("laboon"))
    archiveFileName.set("laboon-bukkit-api.jar")
    from({ laboonBukkitJar.map { zipTree(it) } }) { include("br/com/laboon/bukkit/**") }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    implementation(project(":party-api"))
    implementation(project(":party-minigames"))

    laboonBukkitJar("br.com.laboon:laboon-bukkit:$laboonVersion@jar")
    compileOnly(files(laboonBukkitApi))
    compileOnly("br.com.laboon:laboon-core:$laboonVersion")
    implementation("br.com.laboon:laboon-game:$laboonGameVersion")
    // ponte de salas com o Redis (room.redis do laboon-game); em execução vem do plugin Laboon
    compileOnly("redis.clients:jedis:7.2.0")

    testImplementation(files(laboonBukkitApi))
    testImplementation("br.com.laboon:laboon-core:$laboonVersion")
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("br.com.laboon:laboon-game:$laboonGameVersion")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v1.21:4.116.3")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    processResources {
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }

    jar {
        enabled = false
    }

    shadowJar {
        archiveBaseName.set("LaboonParty")
        archiveClassifier.set("")
        // cópia própria do Laboon-Game, isolada das cópias dos outros minigames
        relocate("br.com.laboon.game", "br.com.laboon.party.libs.laboongame")
        dependencies {
            include(project(":party-api"))
            include(project(":party-minigames"))
            include(dependency("br.com.laboon:laboon-game"))
        }
    }

    build {
        dependsOn(shadowJar)
    }
}
