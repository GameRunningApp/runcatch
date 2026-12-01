import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// 간편 로그인 앱 키 : 저장소의 gradle.properties에서 읽음 → 팀원은 따로 설정 없이 빌드
// local.properties에 같은 이름이 있으면 그 값이 우선 (개인 테스트용 키). 둘 다 없으면 빈 값 → 앱에서 "설정 필요" 안내
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun appKey(name: String): String =
    localProps.getProperty(name) ?: (project.findProperty(name) as String?) ?: ""
val kakaoNativeAppKey: String = appKey("KAKAO_NATIVE_APP_KEY")
val googleWebClientId: String = appKey("GOOGLE_WEB_CLIENT_ID")

android {
    namespace = "com.cookandroid.runcatch"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.cookandroid.runcatch"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoNativeAppKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        // 카카오계정(웹) 로그인 후 앱으로 돌아오는 주소 : kakao{네이티브 앱 키}://oauth
        manifestPlaceholders["kakaoScheme"] = "kakao$kakaoNativeAppKey"
    }

    buildFeatures {
        buildConfig = true
    }

    // 팀 공용 디버그 키스토어 : 누구 노트북에서 빌드해도 같은 서명(키 해시 · SHA-1)이 되도록 저장소의 키스토어 사용
    // → 카카오 · 구글 콘솔에는 이 키스토어의 지문만 한 번 등록하면 됨 (docs/LOGIN_README.md)
    // 디버그(개발용) 전용이라 비밀번호도 안드로이드 기본값. 출시용 키스토어는 저장소에 올리지 않음
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/runcatch-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            optimization {
                enable = false
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    lint {
        disable += "MissingPermission"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.emoji.picker)
    // 간편 로그인 (카카오 · 구글)
    implementation(libs.kakao.user)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.maplibre.gl:android-sdk:13.6.1")
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}