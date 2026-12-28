import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.jar.JarFile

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
    destinationDirectory.set(layout.buildDirectory.dir("dev-libs"))
    archiveClassifier.set("dev")
    manifest.attributes("MixinConfigs" to "automated_excavation_fuel.mixins.json")
    finalizedBy("reobfJar")
}
tasks.register("stageRuntimeJar") {
    val reobf = tasks.named<net.minecraftforge.gradle.userdev.tasks.RenameJarInPlace>("reobfJar")
    val remapped = reobf.flatMap { it.input } // ForgeGradle 6.0.54 overwrites this declared input in place.
    val canonical = layout.buildDirectory.file("libs/${project.name}-$version.jar")
    dependsOn(reobf)
    inputs.file(remapped).withPropertyName("reobfuscatedJar")
    outputs.file(canonical)
    outputs.upToDateWhen { false }
    doLast {
        check(reobf.get().state.didWork && reobf.get().state.failure == null) { "Expected a successful in-place reobfJar producer" }
        val source = remapped.get().asFile
        val config = "automated_excavation_fuel.mixins.json"
        JarFile(source).use { jar ->
            val manifestConfigs = jar.manifest?.mainAttributes?.getValue("MixinConfigs")?.split(',')?.map(String::trim)
            check(config in manifestConfigs.orEmpty()) { "Runtime manifest does not register $config" }
            check(jar.getJarEntry(config) != null && jar.getJarEntry("com/goodcontent/excavation/Excavation.class") != null
                && jar.getJarEntry("com/goodcontent/excavation/mixin/Crusher.class") != null) { "Runtime Excavation mixin config or classes missing" }
        }
        val target = canonical.get().asFile.toPath()
        Files.createDirectories(target.parent)
        val scratch = Files.createTempFile(target.parent, ".excavation-stage-", ".jar")
        try {
            Files.copy(source.toPath(), scratch, StandardCopyOption.REPLACE_EXISTING)
            check(Files.mismatch(source.toPath(), scratch) == -1L) { "Staged runtime differs from reobfJar output" }
            Files.move(scratch, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(scratch) }
    }
}
tasks.register("verifyFull") { dependsOn("check", "stageRuntimeJar") }
