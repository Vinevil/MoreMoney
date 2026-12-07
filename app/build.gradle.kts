import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val localProperties = Properties().apply {
    val propertiesFile = rootProject.layout.projectDirectory.file("local.properties")
    providers.fileContents(propertiesFile).asText.orNull?.reader()?.use { load(it) }
}
val releaseSigningInputs = mapOf(
    "moremoney.release.storeFile" to "MOREMONEY_RELEASE_STORE_FILE",
    "moremoney.release.storePassword" to "MOREMONEY_RELEASE_STORE_PASSWORD",
    "moremoney.release.keyAlias" to "MOREMONEY_RELEASE_KEY_ALIAS",
    "moremoney.release.keyPassword" to "MOREMONEY_RELEASE_KEY_PASSWORD"
).mapValues { (property, variable) ->
    providers.environmentVariable(variable).orNull?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(property)?.takeIf { it.isNotBlank() }
}
val hasReleaseSigning = releaseSigningInputs.values.any { it != null }
if (hasReleaseSigning) {
    val missing = releaseSigningInputs.filterValues { it == null }.keys
    require(missing.isEmpty()) { "Incomplete MoreMoney release signing configuration. Missing ${missing.joinToString()}." }
}

android {
    namespace = "com.moremoney.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.moremoney.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.6.2"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildFeatures { compose = true }
    androidResources { noCompress += listOf("onnx", "spm", "bin", "nmt") }

    packaging {
        jniLibs.useLegacyPackaging = true
        // Backup restore only uses BC's lightweight cipher APIs.
        resources.excludes += "META-INF/services/java.security.Provider"
        resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }

    val localReleaseSigning = if (hasReleaseSigning) signingConfigs.create("release") {
        storeFile = rootProject.file(requireNotNull(releaseSigningInputs["moremoney.release.storeFile"]))
        storePassword = releaseSigningInputs["moremoney.release.storePassword"]
        keyAlias = releaseSigningInputs["moremoney.release.keyAlias"]
        keyPassword = releaseSigningInputs["moremoney.release.keyPassword"]
    } else null

    buildTypes {
        release {
            localReleaseSigning?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").java.srcDir(rootProject.file("design-tokens"))
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

ksp { arg("room.schemaLocation", file("schemas").absolutePath) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.4")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("com.google.dagger:hilt-android:2.56.2")
    ksp("androidx.room:room-compiler:2.7.1")
    ksp("com.google.dagger:hilt-android-compiler:2.56.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.20.0")
    testImplementation("org.xerial:sqlite-jdbc:3.41.2.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.json:json:20250107")
}

// The Android AAR and JVM jar supply the same Java API. Tests require the JVM JNI library.
configurations.configureEach {
    if (name.endsWith("UnitTestRuntimeClasspath")) {
        exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime-android")
    }
}

androidComponents.onVariants { variant ->
    val capitalName = variant.name.replaceFirstChar { it.uppercaseChar() }
    val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
    val verifyPrivacy = tasks.register("verify${capitalName}Privacy") {
        group = "verification"
        description = "Validates permissions and backup policy in the merged app manifest."
        inputs.file(manifest)
        doLast {
            val androidNamespace = "http://schemas.android.com/apk/res/android"
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val document = factory.newDocumentBuilder().parse(manifest.get().asFile)
            val permitted = setOf(
                "android.permission.USE_BIOMETRIC",
                "android.permission.USE_FINGERPRINT",
                "android.permission.VIBRATE",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.SCHEDULE_EXACT_ALARM",
                "android.permission.RECEIVE_BOOT_COMPLETED",
                "android.permission.WAKE_LOCK",
                "${variant.applicationId.get()}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
            )
            val nodes = document.documentElement.childNodes
            val requested = (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
                .filter { it.tagName.startsWith("uses-permission") }
                .map { it.getAttributeNS(androidNamespace, "name") }.toSet()
            check((requested - permitted).isEmpty()) {
                "Forbidden permissions in merged manifest: ${requested - permitted}"
            }
            val application = document.getElementsByTagName("application").item(0) as Element
            check(application.getAttributeNS(androidNamespace, "allowBackup") == "false")
            logger.lifecycle("Verified ${variant.name} app permissions: ${requested.sorted()}")
        }
    }
    tasks.matching { it.name in setOf("package$capitalName", "bundle$capitalName", "check") }
        .configureEach { dependsOn(verifyPrivacy) }
}
