plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val updateTestHost = (project.findProperty("tracedockUpdateTestHost") as String?)?.trim().orEmpty()
require(updateTestHost.isEmpty() || Regex("^[0-9.]+:[0-9]{2,5}$").matches(updateTestHost)) { "tracedockUpdateTestHost must be ip:port" }

android {
    namespace = "io.github.okayokay312.tracedock"
    compileSdk = 35
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "io.github.okayokay312.tracedock"
        minSdk = 26
        targetSdk = 35
        versionCode = 42
        versionName = "2.2.37"
        // 更新の確認の試験用（手元だけ）：-PtracedockUpdateTestHost=10.0.2.2:8765 の時だけ、その場の試験サーバーを見る。
        // 配布のビルド（CI）では渡さないので空＝GitHub だけ。CI は APK の中の値と通信の設定を検査する
        buildConfigField("String", "UPDATE_TEST_HOST", "\"$updateTestHost\"")
    }

    buildFeatures {
        buildConfig = true
    }

    // 平文の通信を許す設定は、試験サーバーを渡した時だけ差し替える（配布の版は HTTPS だけ）
    sourceSets["main"].res.srcDir(if (updateTestHost.isEmpty()) "src/nsc/release/res" else "src/nsc/updatetest/res")

    buildTypes {
        release {
            // 配布用。署名はここでせず、CI が Secrets の鍵で apksigner を使って行う（鍵の値をビルド設定に持たない）
            isDebuggable = false
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // B2：QR の生成と読み取り（純粋な Java。権限を足さない）
    // Maven Central の core-3.5.3（Apache-2.0）
    implementation("com.google.zxing:core:3.5.3")
    // B3：運転中ロック（Activity Recognition Transition API。Google Play 開発者サービス経由）
    implementation("com.google.android.gms:play-services-location:21.4.0")
}
