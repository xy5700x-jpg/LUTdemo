plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.example.lutdemo"
    compileSdk = 34
    // 与 CI / 本地环境一致的 NDK（r26d）
    ndkVersion = "26.3.11579264"

    defaultConfig {
        applicationId = "com.example.lutdemo"
        minSdk = 29          // Android 10
        targetSdk = 34
        versionCode = 14
        versionName = "3.4"

        ndk {
            // 覆盖真机主流 ABI；LibRaw 解码库按 ABI 分别打包
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                // LibRaw 使用 C++ 异常（内存不足等错误路径）与静态 STL
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
    }

    // LibRaw 0.21.4 源码随仓库内置，交给 CMake 编译成 liblutraw.so
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    // EXIF 解析（官方轻量库，不含任何图像处理 SDK）
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // 预设/参数序列化
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // 端侧语义分割（一键人物/背景蒙版，NNAPI 加速，模型随 APK 内置，不联网）
    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // 图标库：工具分页 / 操作按钮 / 首页能力网格全部图标化（替代纯文字）
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // JVM 单元测试（色调曲线 / 调色管线 / 解析器 / 序列化等纯 Kotlin 逻辑）
    testImplementation("junit:junit:4.13.2")
}
