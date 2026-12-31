plugins {
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    api(project(":CoastAPI"))
    implementation("org.yaml:snakeyaml:2.2")
}

tasks.shadowJar {
    archiveClassifier.set("")
    mergeServiceFiles()
    dependencies {
        include(project(":CoastAPI"))
        include(dependency("org.yaml:snakeyaml"))
    }
}
