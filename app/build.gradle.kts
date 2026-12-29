import java.io.File
import java.util.Base64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.github.avbox.osc"
    compileSdk = libs.versions.compileSdk.get().toInt()
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        applicationId = "com.github.avbox.osc"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        // 版本号随打包次数自动加一级：打包时传入 BUILD_NUMBER（GitHub run 编号），
        // versionName 显示为 1.3.<打包号>，versionCode 同步递增保证能覆盖安装。
        val buildNumber = System.getenv("BUILD_NUMBER")?.toIntOrNull() ?: 0
        versionCode = 100 + buildNumber
        versionName = "1.3.$buildNumber"
        multiDexEnabled = true
        ndk {
            abiFilters += setOf("arm64-v8a")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/beans.xml")
        }
    }

    androidResources {
        localeFilters += listOf("en", "zh", "zh-rCN", "b+zh+Hant", "zh-rTW", "zh-rHK")
    }

    sourceSets {
        getByName("main") {
            java.directories += "src/python/java"
        }
    }

    signingConfigs {
        // 固定 debug 签名：只为每次打包签名一致、能覆盖安装保留数据，不是正式发布签名。
        // keystore 以 base64 内嵌，配置阶段解码到 build 目录再引用。
        create("debugFixed") {
            val keystoreFile = File(layout.buildDirectory.get().asFile, "debug-fixed.keystore")
            keystoreFile.parentFile.mkdirs()
            val keystoreBase64 =
        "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" +
        "5PaPJoKOXwICCAA="
            keystoreFile.writeBytes(Base64.getMimeDecoder().decode(keystoreBase64))
            storeFile = keystoreFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "PKCS12"
        }
        val storeFilePath = project.findProperty("RELEASE_STORE_FILE") as String? ?: ".key/app-release.jks"
        val storeFileResolved = rootProject.file(storeFilePath)
        if (storeFileResolved.exists()) {
            create("release") {
                storeFile = storeFileResolved
                storePassword = project.findProperty("RELEASE_STORE_PASSWORD") as String
                keyAlias = project.findProperty("RELEASE_KEY_ALIAS") as String
                keyPassword = project.findProperty("RELEASE_KEY_PASSWORD") as String
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debugFixed")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("release")?.let { signingConfig = it }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-python.pro")
        }
    }
    splits {
        abi {
            isEnable = false
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("AVBox_${variant.buildType}.apk")
        }
    }
}

dependencies {
    api(fileTree("libs") { include("*.jar", "*.aar") })

    implementation(libs.nanohttpd)
    implementation(libs.cling.core)
    implementation(libs.cling.support)
    compileOnly(libs.cdi.api)
    compileOnly(libs.javax.inject)
    compileOnly(libs.javax.annotation.api)
    compileOnly(libs.javax.servlet.api)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.media)
    implementation(libs.okhttp)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.kotlinx.coroutines.android)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.okio)
    implementation(libs.gson)
    implementation(libs.autosize)
    implementation(libs.xstream) {
        exclude(group = "xmlpull", module = "xmlpull")
        exclude(group = "xpp3", module = "xpp3_min")
    }
    implementation(libs.mmkv)
    implementation(libs.danmaku.flame.master)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.rtsp)
    implementation(libs.media3.datasource)
    implementation(libs.media3.datasource.rtmp)
    implementation(libs.media3.database)
    implementation(libs.media3.ui)
    implementation(libs.media3.ffmpeg.decoder)
    implementation(libs.media3.effect)
    // MPV 内核（arm64 only 已由 abiFilters 限定）；IJK 已移除
    implementation(libs.libmpv)
    implementation(project(":quickjs"))
    implementation(project(":pyramid"))

    implementation(libs.xx.permissions)
    implementation(libs.jsoup)
    implementation(libs.commons.io)
    implementation(libs.juniversalchardet)
    implementation(libs.zxing.core)
    implementation(libs.sardine) {
        exclude(group = "xpp3", module = "xpp3")
    }

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // 媒体徽章图有 SVG（如 Obsidian 黑金包），coil-svg 自动注册解码
    implementation(libs.coil.svg)
    implementation(libs.materialkolor)
    implementation(project(":libs:backdrop"))
    implementation(libs.capsule)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}

configurations.configureEach {
    exclude(group = "io.antmedia", module = "rtmp-client")
}
