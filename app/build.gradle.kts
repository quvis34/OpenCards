import org.gradle.api.tasks.Exec

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.opencards.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.opencards.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.4.2-beta"
    }

    val releaseKeystore = System.getenv("OPENCARDS_KEYSTORE")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("OPENCARDS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("OPENCARDS_KEY_ALIAS")
                keyPassword = System.getenv("OPENCARDS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = false
        viewBinding = false
    }

    bundle {
        language {
            // The app has its own language picker, so keep all locales in the base APK.
            enableSplit = false
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        // Xposed is provided by the framework at runtime and is compile-only here.
        disable += "MissingClass"
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/AL2.0",
            "META-INF/LGPL2.1",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*"
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    compileOnly(project(":xposed-stubs"))
    testImplementation("junit:junit:4.13.2")
}

// The NFC helper is a tiny standalone dex that runs through app_process.
// Build it from tools/nci/Nci.java instead of committing a binary blob.
val nciAssets = layout.buildDirectory.dir("generated/nci/assets")
val nciWork = layout.buildDirectory.dir("generated/nci/work")
val buildNci by tasks.registering(Exec::class) {
    val sdk = android.sdkDirectory
    val buildTools = sdk.resolve("build-tools").listFiles()
        ?.filter { it.isDirectory }
        ?.maxByOrNull { it.name }
    val platform = sdk.resolve("platforms").listFiles()
        ?.filter { it.isDirectory }
        ?.maxByOrNull { it.name.substringAfter("android-").toIntOrNull() ?: 0 }
    val d8 = buildTools?.resolve("d8")
    val androidJar = platform?.resolve("android.jar")
    inputs.file(rootProject.file("tools/nci/Nci.java"))
    inputs.dir(rootProject.file("tools/nci/stubs"))
    outputs.file(nciAssets.map { it.file("nci.dex") })
    doFirst {
        require(d8 != null && d8.exists()) {
            "d8 not found in the Android SDK build-tools"
        }
        require(androidJar != null && androidJar.exists()) {
            "android.jar not found in the Android SDK platforms"
        }
        nciAssets.get().asFile.mkdirs()
        nciWork.get().asFile.mkdirs()
    }
    environment("ANDROID_JAR", androidJar?.absolutePath ?: "")
    environment("D8", d8?.absolutePath ?: "")
    environment("OUT", nciAssets.get().asFile.absolutePath)
    environment("WORK", nciWork.get().asFile.absolutePath)
    commandLine("sh", rootProject.file("tools/build_nci.sh").absolutePath)
}
android.sourceSets.getByName("main").assets.srcDir(nciAssets.get().asFile)
tasks.named("preBuild").configure { dependsOn(buildNci) }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }
    .configureEach { dependsOn(buildNci) }
