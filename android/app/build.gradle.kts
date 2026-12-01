import java.util.Properties

plugins {
    id("com.android.application")
}

// Claude API 키: 개발자가 빌드할 때만 넣는다. (사용자 화면에는 입력 칸이 없다)
//  1) android/local.properties 에  CLAUDE_API_KEY=sk-ant-...   (이 파일은 git에 올라가지 않는다)
//  2) 없으면 환경 변수 CLAUDE_API_KEY
// 둘 다 없으면 빈 값 → 앱은 기본 질문·키워드 판정만 쓴다. 키가 든 APK는 apk/ 폴더에 커밋하지 않는다.
val claudeApiKey: String = run {
    val props = Properties()
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { props.load(it) }
    (props.getProperty("CLAUDE_API_KEY") ?: System.getenv("CLAUDE_API_KEY") ?: "").trim()
}

android {
    namespace = "com.shimpyo.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shimpyo.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 74
        versionName = "0.74"
        buildConfigField("String", "CLAUDE_API_KEY", "\"" + claudeApiKey.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
