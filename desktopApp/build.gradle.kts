import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "com.jakld.bewerbstimer.desktop.MainKt"
        // Lets Main.kt set the X11 window class (WM_CLASS) to match the Linux launcher.
        jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
        // `./gradlew :desktopApp:run -PwsUrl=ws://127.0.0.1:8080/ws` talks to the fake ESP.
        providers.gradleProperty("wsUrl").orNull?.let { jvmArgs("-Dbewerbstimer.wsUrl=$it") }
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "BewerbsTimer"
            // MSI needs a purely numeric MAJOR.MINOR.BUILD version.
            packageVersion = providers.gradleProperty("appVersion").map { it.removePrefix("v") }.getOrElse("1.0.1")
            description = "Stoppuhr für den BewerbsTimer (ESP32)"
            vendor = "jakld"
            modules("java.desktop", "java.prefs", "java.net.http", "jdk.unsupported")
            linux {
                iconFile.set(project.file("src/main/resources/icon.png"))
                shortcut = true
            }
            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menuGroup = "BewerbsTimer"
                shortcut = true
                upgradeUuid = "4f0d5e0c-7a7e-4d3b-9a39-8b5e2b1d6c11"
            }
            macOS {
                iconFile.set(project.file("icons/icon.icns"))
                bundleID = "com.jakld.bewerbstimerapp"
            }
        }
    }
}
