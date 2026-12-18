plugins {
    id("com.android.application") version "8.9.1"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
android {
    namespace = "cn.purelaunch"
    compileSdk = 35
    defaultConfig {
        applicationId = "cn.purelaunch"
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
    }
    val signingFile = System.getenv("PURE_KEYSTORE")
    if (signingFile != null) signingConfigs.create("publish") {
        storeFile = file(signingFile)
        storePassword = requireNotNull(System.getenv("PURE_STORE_PASSWORD"))
        keyAlias = requireNotNull(System.getenv("PURE_ALIAS"))
        keyPassword = requireNotNull(System.getenv("PURE_KEY_PASSWORD"))
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = when {
                providers.gradleProperty("previewSigning").orNull == "true" -> signingConfigs.getByName("debug")
                signingFile != null -> signingConfigs.getByName("publish")
                else -> null
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; aidl = true }
}
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    testImplementation("junit:junit:4.13.2")
}


// Java 17 Gradle test workers can lose non-ASCII classpath entries on Windows.
// Separate each checkout so simultaneous classrooms or worktrees do not share outputs.
val overrideDir = providers.gradleProperty("pureBuildDir").orNull
if (overrideDir != null) {
    layout.buildDirectory.set(file(overrideDir))
} else if (File.separatorChar == '\\' && projectDir.path.any { it.code > 127 }) {
    val checkout = projectDir.absolutePath.hashCode().toUInt().toString(16)
    layout.buildDirectory.set(gradle.gradleUserHomeDir.resolve("purelaunch-build/$checkout/app"))
}
tasks.register("printBuildDirectory") {
    doLast { println(layout.buildDirectory.get().asFile) }
}


// Android build-tools on Windows can emit non-UTF-8 depfiles for Chinese source paths.
if (File.separatorChar == '\\' && projectDir.path.any { it.code > 127 }) {
    val staged = layout.buildDirectory.dir("stagedAidl")
    val stageAidl by tasks.registering(Sync::class) {
        from("src/main/aidl")
        into(staged)
    }
    android.sourceSets.configureEach {
        aidl.setSrcDirs(if (name == "main") listOf(staged) else emptyList<File>())
    }
    tasks.matching { it.name.startsWith("compile") && it.name.endsWith("Aidl") }
        .configureEach { dependsOn(stageAidl) }
}
