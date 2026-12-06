plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
val collectionAssets = tasks.register<Sync>("collectLiterature") {
    from("../src/desktopMain/resources/literature") { into("literature") }
    from("../../THIRD_PARTY_NOTICES.md")
    into(layout.buildDirectory.dir("generated/collection"))
}
android {
    namespace = "org.friendglish.reader"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "org.friendglish.reader"
        minSdk = 23
        targetSdk = 35
        versionCode = 4
        versionName = "0.3.0.13"
    }
    buildFeatures { compose = true }
    sourceSets["main"].java.srcDir("../src/commonMain/kotlin")
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/collection"))
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.foundation:foundation:1.7.5")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("com.google.code.gson:gson:2.10.1")
}
tasks.named("preBuild") { dependsOn(collectionAssets) }
