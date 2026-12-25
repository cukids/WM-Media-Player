import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val openSubtitlesApiKey: String = (localProps.getProperty("OPENSUBTITLES_API_KEY")
    ?: System.getenv("OPENSUBTITLES_API_KEY")
    ?: "").replace("\"", "")

val watchmongPlayerApiKey: String = (System.getenv("WATCHMONG_PLAYER_API_KEY")
    ?: localProps.getProperty("WATCHMONG_PLAYER_API_KEY")
    ?: "").replace("\"", "")

val playStoreFile = System.getenv("PLAY_UPLOAD_KEYSTORE")
val playKeyAlias = System.getenv("PLAY_UPLOAD_KEY_ALIAS")
val playStorePassword = System.getenv("PLAY_UPLOAD_STORE_PASSWORD")
val playKeyPassword = System.getenv("PLAY_UPLOAD_KEY_PASSWORD") ?: playStorePassword
val signForPlay = listOf(playStoreFile, playKeyAlias, playStorePassword, playKeyPassword).all { !it.isNullOrBlank() }

android {
    if (signForPlay) {
        signingConfigs.create("playUpload") {
            storeFile = rootProject.file(requireNotNull(playStoreFile))
            storePassword = playStorePassword
            keyAlias = playKeyAlias
            keyPassword = playKeyPassword
        }
    }
    namespace = "com.appsonlab.watchmongplayer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.appsonlab.watchmongplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = 84
        versionName = "1.9.64"

        buildConfigField("boolean", "PLAY_RELEASE", "false")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "OPENSUBTITLES_API_KEY",
            "\"$openSubtitlesApiKey\""
        )
        buildConfigField("String", "OPENSUBTITLES_USER_AGENT", "\"WatchmongPlayer v1.9.64\"")
        buildConfigField("String", "WATCHMONG_BASE_URL", "\"https://watchmong.com\"")
        buildConfigField("String", "WATCHMONG_PLAYER_API_KEY", "\"$watchmongPlayerApiKey\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = if (providers.gradleProperty("wmParallelTestInstall").orNull == "true") ".test22.locale" else ".test22"
        }
        release {
            buildConfigField("boolean", "PLAY_RELEASE", "true")
            if (signForPlay) signingConfig = signingConfigs.getByName("playUpload")
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions.unitTests.isIncludeAndroidResources = true

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/versions/*/OSGI-INF/MANIFEST.MF"
            excludes += "META-INF/versions/**"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/NOTICE*"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/maven/**"
        }
    }
}

dependencies {
    implementation("dev.chrisbanes.haze:haze-android:1.5.3") {
        // AndroidX supplies the Android Compose runtime from the BOM below.
        exclude(group = "org.jetbrains.compose.ui")
        exclude(group = "org.jetbrains.compose.foundation")
    }
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.navigation:navigation-compose:2.9.0")

    // Media3 ExoPlayer (stable 1.11.1)
    val media3Version = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-transformer:$media3Version")
    implementation("androidx.media3:media3-effect:$media3Version")
    implementation("io.put:media3-ffmpeg-decoder:1.11.1+2")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")

    // Wireless Casting (Google Cast / Chromecast + AndroidX MediaRouter)
    implementation("com.google.android.gms:play-services-cast-framework:21.5.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")


    // Image loading for Watchmong posters & backdrops
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Networking & JSON (OpenSubtitles REST API v1, WebDAV, Watchmong metadata)
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.19.1")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Multi-protocol Network Storage: SMB2/3, FTP/FTPS, SFTP
    implementation("com.hierynomus:smbj:0.14.0")
    implementation("commons-net:commons-net:3.13.0")
    implementation("com.github.mwiede:jsch:2.28.6")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
