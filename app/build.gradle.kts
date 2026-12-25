import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.time.Duration
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.poolcrm.vqrkz"
    minSdk = 24
    targetSdk = 36
    versionCode = 183
    versionName = "183.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    val envProps = Properties().apply {
      val envFile = rootProject.file(".env").takeIf { it.exists() }
        ?: rootProject.file(".env.example").takeIf { it.exists() }
      if (envFile != null) {
        envFile.inputStream().use { load(it) }
      }
    }
    val resolvedMapsApiKey = (
      System.getenv("MAPS_API_KEY")?.takeIf { it.isNotBlank() }
        ?: envProps.getProperty("MAPS_API_KEY")?.takeIf { it.isNotBlank() }
        ?: ""
      ).trim().takeUnless { it == "MY_MAPS_API_KEY" || it.startsWith("YOUR_") } ?: ""
    manifestPlaceholders["MAPS_API_KEY"] = resolvedMapsApiKey.ifBlank { "UNCONFIGURED" }
    buildConfigField(
      "String",
      "OPTIONAL_MAPS_API_KEY",
      "\"${resolvedMapsApiKey.replace("\\", "\\\\").replace("\"", "\\\"")}\""
    )
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all { it.jvmArgs("--add-opens=java.base/java.net=ALL-UNNAMED") }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
  lint {
    abortOnError = false
    checkReleaseBuilds = false
  }
  packaging {
    resources {
      excludes += listOf("META-INF/NOTICE.md", "META-INF/LICENSE.md")
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("TWILIO_ACCOUNT_SID")
  ignoreList.add("TWILIO_AUTH_TOKEN")
  ignoreList.add("TWILIO_FROM_NUMBER")
  ignoreList.add("ALLOWED_ADMIN_EMAILS")
  ignoreList.add("SMTP_USER")
  ignoreList.add("SMTP_PASS")
  ignoreList.add("SMTP_HOST")
  ignoreList.add("SMTP_PORT")
  ignoreList.add("SMTP_FROM_NAME")
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  // Firestore & Firebase Auth via Credential Manager
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.androidx.fragment.ktx)
  implementation(libs.androidx.biometric)
  implementation(libs.play.services.location)
  implementation(libs.play.services.maps)
  implementation(libs.maps.compose)
  implementation(libs.android.mail)
  implementation(libs.android.activation)
  implementation(libs.androidx.work.runtime.ktx)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "kspDebug"(libs.androidx.room.compiler)
  "kspRelease"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

class KspAwtExceptionGuard : org.gradle.api.Action<org.gradle.api.Task>, java.io.Serializable {
  override fun execute(task: org.gradle.api.Task) {
    install()
  }

  companion object {
    private val safeHandler = Thread.UncaughtExceptionHandler { thread, throwable ->
      val isBenignKspAwtTeardown =
        thread.name.startsWith("AWT-EventQueue") &&
          throwable is NullPointerException &&
          (throwable.message?.contains("ksp.com.intellij.openapi") == true ||
            throwable.stackTrace.any { it.className.startsWith("ksp.com.intellij.") })
      if (!isBenignKspAwtTeardown) {
        System.err.println("Exception in thread \"${thread.name}\" $throwable")
        throwable.printStackTrace(System.err)
      }
    }

    fun install() {
      if (Thread.getDefaultUncaughtExceptionHandler() !== safeHandler) {
        Thread.setDefaultUncaughtExceptionHandler(safeHandler)
      }
      Thread.getAllStackTraces().keys
        .filter { it.name.startsWith("AWT-EventQueue") }
        .forEach { awtThread ->
          if (awtThread.uncaughtExceptionHandler !== safeHandler) {
            awtThread.uncaughtExceptionHandler = safeHandler
          }
        }
    }
  }
}

KspAwtExceptionGuard.install()

tasks.matching { it.name.startsWith("ksp") }.configureEach {
  doFirst(KspAwtExceptionGuard())
}

composeCompiler {
  includeTraceMarkers = false
}

tasks.withType<Test> {
  failFast = true
  timeout.set(Duration.ofMinutes(2))
  testLogging {
    events("passed", "failed", "skipped")
  }
}
