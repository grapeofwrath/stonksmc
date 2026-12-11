import xyz.jpenilla.runpaper.task.RunServer
import java.net.URI
import java.security.MessageDigest

plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "dev.grapeofwrath"
version = "0.2.0-SNAPSHOT"

val minecraftVersion = "26.3"
// Built against, and tested on, Purpur.
val purpurBuild = "2661"
val purpurMd5 = "555bf273fec88a7d0912c4de918b1f3f"
val purpurJar = layout.buildDirectory.file("purpur/purpur-$minecraftVersion-$purpurBuild.jar")

repositories {
    mavenCentral()
    maven("https://repo.purpurmc.org/snapshots")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("org.purpurmc.purpur:purpur-api:$minecraftVersion.build.$purpurBuild-stable")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = 25
    }

    test {
        useJUnitPlatform()
    }

    processResources {
        filteringCharset = "UTF-8"
        val props = mapOf("version" to project.version, "apiVersion" to minecraftVersion)
        inputs.properties(props)
        filesMatching("paper-plugin.yml") {
            expand(props)
        }
    }

    val downloadPurpur = register("downloadPurpur") {
        description = "Downloads the Purpur server jar."
        val out = purpurJar
        val url = "https://api.purpurmc.org/v2/purpur/$minecraftVersion/$purpurBuild/download"
        val md5 = purpurMd5
        val build = purpurBuild
        outputs.file(out)
        doLast {
            val file = out.get().asFile
            file.parentFile.mkdirs()
            val bytes = URI(url).toURL().openStream().use { it.readBytes() }
            val got = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
            check(got == md5) { "Purpur $build md5 is $got, expected $md5" }
            file.writeBytes(bytes)
        }
    }

    runServer {
        // Local Purpur server in ./run with the plugin loaded.
        dependsOn(downloadPurpur)
        serverJar(purpurJar)
        minecraftVersion(minecraftVersion)
        jvmArgs("-Dcom.mojang.eula.agree=true")
    }

    // Loopback-only Purpur server for playtests, in ./run-test. Start it with tools/playtest/server.
    register<RunServer>("runTestServer") {
        group = "run paper"
        description = "Runs the loopback-only Purpur playtest server in ./run-test."
        dependsOn(downloadPurpur)
        serverJar(purpurJar)
        minecraftVersion(minecraftVersion)
        runDirectory = layout.projectDirectory.dir("run-test")
        pluginJars(jar.flatMap { it.archiveFile })
        jvmArgs("-Dcom.mojang.eula.agree=true", "-Xmx1536m")
    }
}
