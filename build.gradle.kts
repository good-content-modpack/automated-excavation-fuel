plugins {
    `java-library`
    id("net.minecraftforge.gradle") version "6.0.54"
}

group = "com.goodcontent"
version = "0.1.0"
java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))
minecraft { mappings("official", "1.20.1") }
repositories {
    mavenCentral()
    maven("https://maven.createmod.net")
    maven("https://maven.minecraftforge.net")
    maven("https://maven.ithundxr.dev/mirror")
    maven("https://www.cursemaven.com") { content { includeGroup("curse.maven") } }
}
fun mapped(module: String) = requireNotNull(extensions.getByName("fg").withGroovyBuilder { "deobf"(module) })
dependencies {
    minecraft("net.minecraftforge:forge:1.20.1-47.4.29")
    compileOnly(mapped("com.simibubi.create:create-1.20.1:6.0.8-291:slim"))
    compileOnly(mapped("net.createmod.ponder:Ponder-Forge-1.20.1:1.0.91"))
    compileOnly(mapped("dev.engine-room.flywheel:flywheel-forge-api-1.20.1:1.0.5"))
    compileOnly(mapped("com.tterrag.registrate:Registrate:MC1.20-1.3.3"))
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.4")
    runtimeOnly("io.github.llamalad7:mixinextras-forge:0.5.4")
    compileOnly(mapped("curse.maven:ars-nouveau-401955:6688854"))
    compileOnly(mapped("curse.maven:tconstruct-74072:8944121"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}
tasks.test { useJUnitPlatform() }
tasks.jar {
    manifest.attributes("MixinConfigs" to "automated_excavation_fuel.mixins.json")
    finalizedBy("reobfJar")
}
tasks.register<Copy>("stageRuntimeJar") {
    dependsOn("reobfJar")
    from(layout.buildDirectory.file("reobfJar/output.jar"))
    into(layout.buildDirectory.dir("libs"))
    rename { "${project.name}-$version.jar" }
}
tasks.register("verifyFull") { dependsOn("check", "stageRuntimeJar") }
