plugins {
    alias(libs.plugins.android.library)
}

android {
    if (providers.gradleProperty("localAidl").isPresent) sourceSets.getByName("main").java.srcDir("build/local-aidl")
    namespace = "com.leekleak.shizukuintegration"
    buildToolsVersion = "37.0.0"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 28

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures {
        aidl = !providers.gradleProperty("localAidl").isPresent
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.timber)
}

