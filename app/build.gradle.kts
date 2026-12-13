plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlinCompose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services) apply false
    id("com.huawei.agconnect.agcp")
}

if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.lloyd.wellspring"
    compileSdk = 36
    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.lloyd.wellspring"
        minSdk = 24
        targetSdk = 36
        versionCode = 108
        versionName = "2.4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BIBLE_KEY", "\"${providers.gradleProperty("apiBibleKey").orElse("").get()}\"")
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }

    flavorDimensions += "store"
    productFlavors {
        create("googlePlay") {
            dimension = "store"
        }
        create("uptodown") {
            dimension = "store"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.material3)
    implementation(libs.material)
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation("com.huawei.agconnect:agconnect-core:1.5.2.300")

    implementation("com.google.android.gms:play-services-base:18.5.0")
    implementation("com.huawei.hms:base:6.12.0.300")
    implementation("com.huawei.hms:appservice:6.12.0.300") {
        exclude(group = "com.huawei.hms", module = "apptouch")
    }
    implementation("com.huawei.hms:apptouch:6.3.0.302")

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.google.play.review)
    implementation(libs.google.play.review.ktx)
}

apply(plugin = "com.huawei.agconnect")
