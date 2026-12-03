plugins {
    kotlin("multiplatform") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
kotlin {
    jvm("desktop")
    jvmToolchain(17)
    sourceSets {
        commonTest.dependencies { implementation(kotlin("test")) }
        val desktopMain by getting {
            dependencies { implementation(compose.desktop.currentOs); implementation("com.google.code.gson:gson:2.10.1") }
        }
    }
}
tasks.named<Copy>("desktopProcessResources") {
    from("../content") { include("story.json", "dictionary.json") }
    from("../assets") { include("Garage.png", "Friendglish.ico") }
}
compose.desktop.application {
    mainClass = "MainKt"
    nativeDistributions {
        modules("jdk.unsupported")
        packageName = "Friendglish"
        packageVersion = "0.3.0"
        windows { iconFile.set(project.file("../assets/Friendglish.ico")) }
    }
}



