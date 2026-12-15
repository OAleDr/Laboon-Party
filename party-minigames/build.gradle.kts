val paperApiVersion: String by project

/* Os minigames só conhecem a party-api: nada do núcleo, do Laboon nem de outro minigame. */
dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly(project(":party-api"))

    testImplementation(project(":party-api"))
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
