import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val keystorePropertiesFile = rootProject.file("key.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        load(FileInputStream(keystorePropertiesFile))
    }
}

android {
    namespace = "de.jeanlucmakiola.clockula"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.coldestbow30654.betterclock"
        minSdk = 29
        targetSdk = 36
        // Committed values are the single source of truth for a release:
        //   - main branch: stable X.Y.Z -> GitHub Release (triggers release.yml)
        //   - dev branch: optional X.Y.Z-dev / X.Y.Z-dev.N -> Pre-release via
        //     workflow_dispatch when needed
        // versionCode is globally strictly monotonic across dev and stable
        // releases (1.0.0 baseline: 1000099; increment by +1 thereafter).
        // scripts/version_info.sh --check validates format and monotonicity.
        versionCode = 1000099
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }

    // Optional per-ABI splits (+ universal APK) enabled strictly via -PsplitAbis=true
    // so local debug/releaseTest builds and verify-release.sh keep single APK paths.
    // All split APKs share the same monotonic versionCode for consistent upgrades.
    val enableAbiSplits = project.findProperty("splitAbis") == "true"
    if (enableAbiSplits) {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
                isUniversalApk = true
            }
        }
    }

    buildTypes {
        release {
            // Keep release builds reproducible for F-Droid: don't let AGP embed
            // build-environment git metadata (META-INF/version-control-info.textproto),
            // whose `revision`/path content varies by build machine and is the only
            // thing that otherwise differs from a clean from-source rebuild.
            vcsInfo { include = false }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        // A locally-installable twin of `release`: same R8 shrinking + obfuscation
        // and resource shrinking, but debug-signed and given its own applicationId
        // suffix so it installs alongside both the production app (signed with the
        // real key) and the debug build. Used to smoke-test a release candidate on
        // a real device before merging to main — R8-only breakage and first-run/
        // permission states don't surface in the unminified debug build, nor on a
        // device that already holds the permission. Never published. See
        // docs/RELEASING.md.
        create("releaseTest") {
            initWith(getByName("release"))
            applicationIdSuffix = ".releasetest"
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Don't embed AGP's dependency-metadata block in the APK signing block. It's
    // a Play-oriented blob, and F-Droid's reproducible-build scanner rejects any
    // "extra signing block" — so leaving it in blocks publishing to the official
    // repo. It lives in the signing block, not the zip entries, so disabling it
    // doesn't change the build output (reproducibility is unaffected).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Ship the prebuilt .so files (datastore's shared counter) exactly as the
        // AAR has them. AGP strips them only when an NDK happens to be installed,
        // so CI and F-Droid's buildserver would otherwise disagree on the bytes.
        jniLibs {
            keepDebugSymbols += "**/*.so"
        }
    }

    lint {
        // Community translations are expected to be partial — a missing string
        // falls back to the English base at runtime — so don't fail the build on
        // it. Likewise a translated <plurals> may not fill every CLDR quantity
        // form its locale defines (e.g. Arabic needs "zero"); the missing form
        // falls back to "other" at runtime, so MissingQuantity is informational
        // too. Stale/extra keys (ExtraTranslation) stay fatal; scripts/
        // check_translations.py guards the same invariants with clearer,
        // translator-facing messages.
        informational += listOf("MissingTranslation", "MissingQuantity")
    }

    // The exported schema doubles as an androidTest asset, so M3's
    // MigrationTestHelper can open a v1 database on the device.
    sourceSets {
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
    }

    testOptions {
        unitTests {
            all { it.useJUnitPlatform() }
            isReturnDefaultValues = true
        }
    }
}

// Export the Room schema to a committed directory: migrations are only
// reviewable, and only testable, against a recorded previous version.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Compile against the library versions the APK actually ships. floret-kit's
// `implementation` deps reach only the runtime classpath, so a newer material3
// there once won at runtime while the app compiled against an older one, and
// a removed ButtonGroup overload crashed every tab with NoSuchMethodError (#10).
// Bundle local license, provenance, privacy policy and changelog documents into assets/legal/
// so in-app legal/changelog pages work 100% offline with zero duplicate checked-in files.
abstract class SyncLegalAssetsTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceFiles: ConfigurableFileCollection

    @get:Input
    abstract val targetByPath: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun sync() {
        val legalDir = outputDir.get().asFile.resolve("legal")
        legalDir.deleteRecursively()
        legalDir.mkdirs()
        val mapping = targetByPath.get()
        sourceFiles.files.forEach { src ->
            val targetName = mapping[src.canonicalPath]
                ?: error("Missing target name for legal asset: ${src.canonicalPath}")
            src.copyTo(legalDir.resolve(targetName), overwrite = true)
        }
    }
}

val syncLegalAssets = tasks.register<SyncLegalAssetsTask>("syncLegalAssets") {
    val root = rootProject.layout.projectDirectory
    val entries = linkedMapOf(
        "LICENSE.txt" to root.file("LICENSE").asFile,
        "MIT.txt" to root.file("licenses/MIT.txt").asFile,
        "Apache-2.0.txt" to root.file("licenses/Apache-2.0.txt").asFile,
        "floret-core-NOTICE.txt" to root.file("floret-kit/floret-core/NOTICE").asFile,
        "MPL-2.0.txt" to root.file("floret-kit/floret-core/dav/LICENSE").asFile,
        "privacy-zh.md" to root.file("docs/PRIVACY.md").asFile,
        "privacy-en.md" to root.file("docs/en/PRIVACY.md").asFile,
        "provenance-zh.md" to root.file("docs/PROVENANCE.md").asFile,
        "provenance-en.md" to root.file("docs/en/PROVENANCE.md").asFile,
        "changelog-zh.md" to root.file("CHANGELOG.md").asFile,
        "changelog-en.md" to root.file("CHANGELOG.en.md").asFile,
    )
    sourceFiles.from(entries.values)
    targetByPath.set(entries.entries.associate { (name, file) -> file.canonicalPath to name })
}

// Compile against the library versions the APK actually ships. floret-kit's
// `implementation` deps reach only the runtime classpath, so a newer material3
// there once won at runtime while the app compiled against an older one, and
// a removed ButtonGroup overload crashed every tab with NoSuchMethodError (#10).
androidComponents {
    onVariants { variant ->
        variant.compileConfiguration.shouldResolveConsistentlyWith(variant.runtimeConfiguration)
        variant.sources.assets?.addGeneratedSourceDirectory(
            syncLegalAssets,
            SyncLegalAssetsTask::outputDir,
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material3.adaptive.navigation.suite)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.navigation.compose)
    ksp(libs.hilt.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)

    // Clockula owns its storage — see docs/PLAN.md §0. Nothing above the data
    // layer may import a Room type.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    // M10 home-screen widgets (docs/PLAN.md §9).
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Dual design system (Miuix default / MD3) & optional Liquid Glass (API 33+).
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons)
    implementation(libs.backdrop)
    implementation(libs.kyant.shapes)

    implementation("de.jeanlucmakiola.floret:core-time")
    implementation("de.jeanlucmakiola.floret:core-locale")
    implementation("de.jeanlucmakiola.floret:core-crash")
    implementation("de.jeanlucmakiola.floret:core-prefs")
    implementation("de.jeanlucmakiola.floret:core-backup")
    implementation("de.jeanlucmakiola.floret:core-android")
    implementation("de.jeanlucmakiola.floret:core-di")
    implementation("de.jeanlucmakiola.floret:identity")
    implementation("de.jeanlucmakiola.floret:components")
    implementation("de.jeanlucmakiola.floret:glance")
    implementation("de.jeanlucmakiola.floret:ring")

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.truth)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.lifecycle.viewmodel.savedstate)

    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.truth)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
}
