import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlinx.serialization)
}

kotlin {
    jvm("desktop")

    sourceSets {
        val desktopMain by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)

            implementation("net.java.dev.jna:jna:5.15.0")
            implementation("com.google.zxing:core:3.5.3")
            implementation("org.slf4j:slf4j-nop:2.0.16")
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.ktor.client.okhttp)

            implementation("org.eclipse.platform:org.eclipse.swt.win32.win32.x86_64:3.130.0") {
                exclude(group = "org.eclipse.platform", module = "org.eclipse.swt")
            }
        }
    }
}

val stageNativeLibs by tasks.registering(Sync::class) {
    from(rootProject.file("mpv-x64")) {
        include("libmpv-2.dll")
        into("windows")
    }
    into(layout.buildDirectory.dir("appResources"))
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(stageNativeLibs) }

tasks.matching { it.name == "desktopProcessResources" }.configureEach {
    (this as Copy).from(rootProject.file("secrets.properties"))
}

val versionFile = rootProject.file("version.properties")
val lastVersion: String = Properties().apply { versionFile.inputStream().use { load(it) } }.getProperty("version").trim()
val isRelease = gradle.startParameter.taskNames.any { it.substringAfterLast(':') == "release" }
val appVersion: String = if (!isRelease) lastVersion else {
    val (major, minor, patch) = lastVersion.split('.').map { it.toInt() }
    "$major.$minor.${patch + 1}"
}

val portableZip by tasks.registering(Zip::class) {
    dependsOn("createDistributable")
    from(layout.buildDirectory.dir("compose/binaries/main/app"))
    destinationDirectory.set(layout.buildDirectory.dir("compose/binaries/main/portable"))
    archiveFileName.set("Anixart-$appVersion-portable.zip")
    isZip64 = true
}

tasks.register("release") {
    group = "distribution"
    description = "Собирает exe, msi и portable следующей версии в builds/v<версия>/"
    dependsOn("packageExe", "packageMsi", portableZip)
    val binaries = layout.buildDirectory.dir("compose/binaries/main")
    doFirst {
        check(rootProject.file("mpv-x64/libmpv-2.dll").exists()) { "Нет mpv-x64/libmpv-2.dll — плеер в билде работать не будет" }
        check(rootProject.file("secrets.properties").exists()) { "Нет secrets.properties — часть источников видео работать не будет" }
    }
    doLast {
        val now = LocalDateTime.now()
        val dir = rootProject.file("builds/v$appVersion").canonicalFile
        check(!dir.exists()) { "Папка $dir уже есть" }
        val root = binaries.get().asFile
        val files = listOf(
            root.resolve("exe/Anixart-$appVersion.exe") to "Anixart-$appVersion-setup.exe",
            root.resolve("msi/Anixart-$appVersion.msi") to "Anixart-$appVersion-setup.msi",
            root.resolve("portable/Anixart-$appVersion-portable.zip") to "Anixart-$appVersion-portable.zip"
        )
        files.forEach { (f, _) -> check(f.exists()) { "Не собран $f" } }
        dir.mkdirs()
        val info = StringBuilder("Anixart Desktop $appVersion\nСобрано: ${now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}\n\nSHA-256:\n")
        files.forEach { (from, to) ->
            val target = dir.resolve(to)
            from.copyTo(target)
            val md = MessageDigest.getInstance("SHA-256")
            target.inputStream().use { input ->
                val buf = ByteArray(1 shl 20)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            info.append(md.digest().joinToString("") { "%02x".format(it) }).append("  ").append(to).append('\n')
        }
        dir.resolve("BUILD_INFO.txt").writeText(info.toString())
        versionFile.writeText("version=$appVersion\n")
        println("Билд готов: $dir")
    }
}

compose.desktop {
    application {
        mainClass = "com.anixart.desktop.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Xmx1536m")

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "Anixart"
            packageVersion = appVersion
            description = "Anixart Desktop"
            copyright = "© 2026 Anixart Community"
            vendor = "Anixart Community"
            appResourcesRootDir.set(layout.buildDirectory.dir("appResources"))
            modules("java.instrument", "java.management", "java.net.http", "jdk.unsupported", "jdk.charsets", "jdk.localedata", "jdk.crypto.ec")

            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menuGroup = "Anixart"
                shortcut = true
                menu = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "a1e6cefc-6c0c-466c-915b-a5295ef1bdde"
            }
        }
    }
}
