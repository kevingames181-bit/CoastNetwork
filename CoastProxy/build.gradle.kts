plugins {
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

dependencies {
    compileOnly("com.velocitypowered:velocity-api:3.4.0")
    annotationProcessor("com.velocitypowered:velocity-api:3.4.0")
    implementation(project(":CoastAPI"))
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
