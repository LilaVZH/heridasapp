import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val servidorPiloto = providers.gradleProperty("HERIDASAPP_API_URL").orNull
    ?: "https://sin-configurar.invalid"
val urlPiloto = URI(servidorPiloto.trimEnd('/'))
val urlWifi = providers.gradleProperty("HERIDASAPP_WIFI_URL").orNull?.let(::URI)
val recursosWifi = providers.gradleProperty("HERIDASAPP_WIFI_RECURSOS").orNull
if (urlWifi != null) {
    require(urlWifi.scheme == "https" && urlWifi.host != null &&
        urlWifi.rawUserInfo == null && urlWifi.rawQuery == null &&
        urlWifi.rawFragment == null && urlWifi.rawPath.isEmpty()) {
        "HERIDASAPP_WIFI_URL debe ser el origen HTTPS del servidor local."
    }
    requireNotNull(recursosWifi) { "Falta HERIDASAPP_WIFI_RECURSOS." }
}
require(urlPiloto.scheme == "https" && urlPiloto.host != null &&
    urlPiloto.rawUserInfo == null && urlPiloto.rawQuery == null &&
    urlPiloto.rawFragment == null && urlPiloto.rawPath.isEmpty()) {
    "HERIDASAPP_API_URL debe ser el origen HTTPS del backend, sin ruta."
}

android {
    namespace = "com.heridasapp.mobile"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.heridasapp.mobile"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.0.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"http://127.0.0.1:8000\"")
        }
        if (urlWifi != null) {
            create("wifi") {
                initWith(getByName("debug"))
                applicationIdSuffix = ".local"
                matchingFallbacks += "debug"
                buildConfigField("String", "API_BASE_URL", "\"$urlWifi\"")
            }
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"$urlPiloto\"")
            optimization {
                // La optimización por paquetes provocaba IllegalAccessError al iniciar AndroidX.
                enable = false
            }
        }
    }
    if (urlWifi != null) {
        sourceSets.named("wifi") {
            res.srcDir(requireNotNull(recursosWifi))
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
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
