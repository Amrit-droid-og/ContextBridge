import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.contextbridge"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.contextbridge"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "0.6.0"
    }

    // Two distributions. "github": free build from GitHub Releases, Pro is a one-time license key
    // (Gumroad). "play": the paid Google Play build, Pro included, no external payment links (Play policy).
    // Store links live in gradle.properties; an empty value hides that feature.
    fun prop(name: String) = (project.findProperty(name) as String?).orEmpty()
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("boolean", "PRO_INCLUDED", "false")
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("String", "GUMROAD_PRODUCT_ID", "\"${prop("contextbridge.gumroadProductId")}\"")
            buildConfigField("String", "GUMROAD_URL", "\"${prop("contextbridge.gumroadUrl")}\"")
            buildConfigField("String", "DONATE_URL", "\"${prop("contextbridge.donateUrl")}\"")
            buildConfigField("String", "UPI_ID", "\"${prop("contextbridge.upiId")}\"")
            buildConfigField("String", "UPI_PRICE", "\"${prop("contextbridge.upiPrice")}\"")
            buildConfigField("String", "SUPPORT_EMAIL", "\"${prop("contextbridge.supportEmail")}\"")
            buildConfigField("String", "LICENSE_PUBLIC_KEY", "\"${prop("contextbridge.licensePublicKey")}\"")
            buildConfigField("String", "KEY_SERVICE_URL", "\"${prop("contextbridge.keyServiceUrl")}\"")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "PRO_INCLUDED", "true")
            buildConfigField("boolean", "SELF_UPDATE", "false") // Play updates the app itself
            buildConfigField("String", "GUMROAD_PRODUCT_ID", "\"\"")
            buildConfigField("String", "GUMROAD_URL", "\"\"")
            buildConfigField("String", "DONATE_URL", "\"\"")
            buildConfigField("String", "UPI_ID", "\"\"")
            buildConfigField("String", "UPI_PRICE", "\"\"")
            buildConfigField("String", "SUPPORT_EMAIL", "\"\"")
            buildConfigField("String", "LICENSE_PUBLIC_KEY", "\"\"")
            buildConfigField("String", "KEY_SERVICE_URL", "\"\"")
        }
    }

    // Release signing comes from keystore.properties (git-ignored). Without it, release builds are unsigned.
    val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
        ?.let { f -> Properties().apply { f.inputStream().use(::load) } }
    signingConfigs {
        if (keystoreProps != null) create("release") {
            storeFile = file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.security.crypto)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
}
