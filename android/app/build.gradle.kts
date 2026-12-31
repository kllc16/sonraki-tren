plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.sonrakitren.app"
  compileSdk { version = release(37) { minorApiLevel = 0 } }
  defaultConfig {
    applicationId = "com.sonrakitren.app"
    minSdk = 29
    targetSdk = 37
    versionCode = 3
    versionName = "1.2"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // Telefonlar: yenileri 64 bit, eski ve ucuz olanların bir kısmı 32 bit.
    ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      // Mağazaya çıkmıyor, APK olarak elden paylaşılıyor. Güncelleme eskisinin üstüne ancak aynı anahtarla kurulur.
      signingConfig = signingConfigs.getByName("debug")
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  // Compose'un hareket kodu testte Android'in iz kaydını çağırıyor; boş dönmesi yeterli.
  testOptions { unitTests.isReturnDefaultValues = true }

  // Sahte Gemini sunucusu hem bilgisayardaki hem telefondaki testlerde kullanılır.
  sourceSets {
    getByName("test").kotlin.directories.add("src/sharedTest/kotlin")
    getByName("androidTest").kotlin.directories.add("src/sharedTest/kotlin")
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  implementation(libs.androidx.lifecycle.runtime.compose)

  // Fotoğraftan yazı okuma; model uygulamanın içinde gelir, internet istemez
  implementation(libs.mlkit.text.recognition)

  // Tarife PDF'inden yazı okuma; Android'in kendi okuyucusu eski sürümlerde yazı vermez
  implementation(libs.pdfbox.android)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)

  testImplementation(libs.junit)
  // Android'in kendi JSON sınıfları bilgisayardaki testte boş döner
  testImplementation(libs.org.json)

  // Telefonda çalışan dokunma testleri
  androidTestImplementation(composeBom)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
