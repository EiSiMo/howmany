import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.aboutlibraries)
}

// The GeCo2 model the app counts with, as exported by model/export.py and published as a release
// asset, so building needs no export. Release builds always take it, or F-Droid could not reproduce
// them; debug builds prefer a local export in model/data, release builds only with -PlocalModel.
// After a new export, publish it as the next model-v<N> release and update the URL and checksum.
val modelAsset = "geco2-int8.onnx"
val publishedModelUrl = "https://github.com/EiSiMo/howmany/releases/download/model-v3/$modelAsset"
val publishedModelSha256 = "4b232c7dc69d2422dbcebd45377143d342e495487211a25a69e1929dd6be36d0"

// Signing keys, from .env at the project root or the environment (see .env.example). Without them,
// release builds stay unsigned, as F-Droid builds them before adding the published signature.
val dotEnv: Map<String, String> =
    rootDir
        .resolve("../.env")
        .takeIf { it.exists() }
        ?.readLines()
        .orEmpty()
        .filter { "=" in it && !it.trimStart().startsWith("#") }
        .associate { it.substringBefore("=").trim() to it.substringAfter("=").trim() }

fun secret(key: String): String? = System.getenv(key) ?: dotEnv[key]

android {
    namespace = "run.moritz.howmany"
    compileSdk = 37

    defaultConfig {
        applicationId = "run.moritz.howmany"
        minSdk = 28
        targetSdk = 37
        versionCode = 10
        versionName = "0.5.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "MODEL_ASSET", "\"$modelAsset\"")
        // The model needs a modern 64-bit ARM phone; other ABIs would only bloat the APK.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        // The app signing key signs what users install, from GitHub, F-Droid and Play alike; Play
        // holds a copy and takes uploads signed with it too.
        secret("SIGNING_KEYSTORE")?.let { keystore ->
            create("signing") {
                storeFile = file(keystore)
                storePassword = secret("SIGNING_PASSWORD")
                keyAlias = "signing"
                keyPassword = storePassword
            }
        }
    }

    // Where the app is installed from. Play's build asks for a review with Google's proprietary
    // library, which F-Droid does not take and which only works for installs from Play anyway.
    flavorDimensions += "store"
    productFlavors {
        // What GitHub and F-Droid ship: open source only.
        create("foss") {
            dimension = "store"
            isDefault = true
        }
        create("play") {
            dimension = "store"
            proguardFile("proguard-play.pro")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("signing")
        }
    }

    // Lets people pick the app's language in the system settings, among those it translates.
    // Keeps only those languages of the libraries, so the app never mixes in a language it lacks.
    androidResources {
        // ObjectCounter maps the model right out of the APK instead of keeping a second copy.
        noCompress += "onnx"
        generateLocaleConfig = true
        localeFilters +=
            listOf("en", "de", "es", "fr", "pt", "ru", "b+zh+Hans", "ar", "fa", "in", "tr", "vi")
    }

    // Leaves out the list of dependencies encrypted for Google, which F-Droid rejects, from the APK
    // and the bundle alike.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Only 64-bit ARM on purpose, see abiFilters.
    lint { disable += "ChromeOsAbiSupport" }

    // Keeps the prebuilt native libraries exactly as their AARs ship them. Stripping them
    // depends on which NDK is installed, so a build server without a matching NDK packages
    // them untouched and the APK stops being reproducible. See F-Droid's Reproducible Builds.
    packaging { jniLibs { keepDebugSymbols += "**/*.so" } }

    // Native code of our own, see src/main/cpp. A fixed NDK, as another would build other binaries
    // and the APK would stop being reproducible.
    ndkVersion = "28.2.13676358"
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin { jvmToolchain(21) }

// Shows why a test failed even in quiet builds, like the pre-commit hook's.
tasks.withType<Test>().configureEach {
    testLogging.quiet {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// The open source licenses the app shows. Works it bundles outside of Gradle's dependencies, like
// the model and the font, are defined in config/.
aboutLibraries { collect { configPath = file("../config") } }

/** Downloads a file and fails unless it has the expected SHA-256 checksum. */
abstract class DownloadFile : DefaultTask() {
    @get:Input abstract val url: Property<String>

    @get:Input abstract val sha256: Property<String>

    @get:OutputFile abstract val file: RegularFileProperty

    @TaskAction
    fun download() {
        val target = file.get().asFile
        val partial = target.resolveSibling("${target.name}.part")
        URI(url.get()).toURL().openStream().use { input ->
            partial.outputStream().use { input.copyTo(it) }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        partial.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        check(actual == sha256.get()) {
            partial.delete()
            "${url.get()} has SHA-256 $actual, expected ${sha256.get()}"
        }
        check(partial.renameTo(target)) { "Could not move $partial to $target" }
    }
}

/** Copies files, like the model and sample images, into generated assets. */
abstract class CopyModelFiles : DefaultTask() {
    @get:InputFiles abstract val files: ConfigurableFileCollection

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val output = outputDir.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        files.forEach { file ->
            check(file.exists()) { "$file missing" }
            file.copyTo(output.resolve(file.name))
        }
    }
}

val modelData = rootDir.resolve("../model/data")
val downloadModel by
    tasks.registering(DownloadFile::class) {
        url = publishedModelUrl
        sha256 = publishedModelSha256
        file = layout.buildDirectory.file("downloads/$modelAsset")
    }
val localModel = modelData.resolve(modelAsset)
val copyPublishedModel by tasks.registering(CopyModelFiles::class) { files.from(downloadModel) }
val copyLocalModel by tasks.registering(CopyModelFiles::class) { files.from(localModel) }
val localModelInRelease = providers.gradleProperty("localModel").isPresent
// FSC-147 test images the benchmark also counts, for comparing app and benchmark results.
val copySample by
    tasks.registering(CopyModelFiles::class) {
        files.from(
            modelData.resolve("images/2147.jpg"),
            modelData.resolve("images/5574.jpg"),
        )
    }

androidComponents {
    onVariants { variant ->
        val useLocalModel =
            if (variant.buildType == "release") localModelInRelease else localModel.exists()
        variant.sources.assets?.addGeneratedSourceDirectory(
            if (useLocalModel) copyLocalModel else copyPublishedModel,
            CopyModelFiles::outputDir,
        )
        variant.androidTest
            ?.sources
            ?.assets
            ?.addGeneratedSourceDirectory(copySample, CopyModelFiles::outputDir)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.core)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.coroutines.android)
    implementation(libs.onnxruntime.android)
    implementation(libs.aboutlibraries.core)
    "playImplementation"(libs.play.review.ktx)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
