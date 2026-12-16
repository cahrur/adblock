import java.util.Properties

plugins {
    id("com.android.application")
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun config(name: String) = "\"${providers.gradleProperty(name).get()}\""

android {
    namespace = "com.mudahdeal.adblock"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mudahdeal.adblock"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.2.0"
        buildConfigField("String", "BLOCKLIST_URL", config("adblock.blocklistUrl"))
        buildConfigField("String", "GAMBLING_LIST_URL", config("adblock.gamblingListUrl"))
        buildConfigField("String", "MALWARE_LIST_URL", config("adblock.malwareListUrl"))
        buildConfigField("String", "ADULT_LIST_URL", config("adblock.adultListUrl"))
        buildConfigField("String", "SOCIAL_LIST_URL", config("adblock.socialListUrl"))
        buildConfigField("String", "FALLBACK_DNS", config("adblock.fallbackDns"))
        buildConfigField("String", "ENCRYPTED_DNS", config("adblock.encryptedDns"))
        buildConfigField("String", "REPOSITORY_URL", config("adblock.repositoryUrl"))
        buildConfigField("String", "DONATE_URL", config("adblock.donateUrl"))
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (!keystoreProperties.isEmpty) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
