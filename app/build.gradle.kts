import com.android.build.api.variant.impl.VariantOutputImpl

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseStoreFile = providers.gradleProperty("lanhangReleaseStoreFile")
val releaseStorePassword = providers.gradleProperty("lanhangReleaseStorePassword")
val releaseKeyAlias = providers.gradleProperty("lanhangReleaseKeyAlias")
val releaseKeyPassword = providers.gradleProperty("lanhangReleaseKeyPassword")
val hasReleaseSigning = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { it.isPresent }

/** 两个变体共用同一版本号；APK 文件名与输出目录里的 versionName 都从它取 */
val appVersionName = "1.2.0"

android {
    namespace = "com.lanhang.miuix"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lanhang.miuix"
        minSdk = 26
        targetSdk = 35
        versionCode = 85
        versionName = appVersionName
        // 私信引入的融云 SDK 每个 ABI 都带一份 ~9MB 的 libRongIMLib.so；x86（32 位模拟器）
        // 没有真实设备，去掉省 9MB。arm64 + armeabi-v7a 覆盖真机，x86_64 覆盖模拟器。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    // 两版本（公开仓库 2026-12-13 起只保留这两个）：
    //   plain = 保守版，不含任何融云 / 私信内容，保留工作圈与工作圈互动消息
    //   demo  = 演示版，独立包名、无需登录、全部数据走本地测试数据，不连云端
    // 含私信的自用版（self）不再随公开仓库分发，源码与 AAR 均不在此仓库。
    // plain 包名与应用名与历史版本一致 → 可直接覆盖升级；demo 用独立 applicationId 可共存。
    flavorDimensions += "edition"
    productFlavors {
        create("plain") {
            dimension = "edition"
            buildConfigField("boolean", "DEMO", "false")
        }
        create("demo") {
            dimension = "edition"
            applicationId = "com.lanhang.miuix.demo"
            resValue("string", "app_name", "蓝航Lite 演示版")
            buildConfigField("boolean", "DEMO", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.create("configuredRelease") {
                    storeFile = file(releaseStoreFile.get())
                    storePassword = releaseStorePassword.get()
                    keyAlias = releaseKeyAlias.get()
                    keyPassword = releaseKeyPassword.get()
                }
            } else {
                // 没提供正式签名（-PlanhangReleaseStoreFile=... 等）时退回 debug keystore：
                // 这样 assembleRelease 出来的包**可以直接安装**，并且能覆盖已装的 debug 包（同签名，不丢登录态）。
                // 真要上架再传那四个 gradle property 换正式签名。
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        compose = true
        // 演示版靠 BuildConfig.DEMO 在运行期分叉数据源
        buildConfig = true
    }
}

// APK 文件名：lanhang-miuix-<versionName>-<flavorName>.apk
// 说明：AGP 8.13.2 的公共 VariantOutput 接口还没有 outputFileName，只能取
// VariantOutputImpl（AGP 官方示例里同样这么写）。versionName 取不到时回落到 appVersionName。
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val versionName = output.versionName.orNull ?: appVersionName
            (output as? VariantOutputImpl)?.outputFileName?.set(
                "lanhang-miuix-$versionName-${variant.flavorName}.apk"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    // 闭源协议层（第五十一轮）：域名、接口路径清单、RSA 公钥加密、Cookie/会话、协议模型
    // 全部编进 engine.aar，App 侧只剩二进制引用 —— 公开源码里看不到接口面。
    // 源码在仓库的 :engine 模块；改完执行
    //   gradle :engine:assembleRelease
    // 再把这个 aar 覆盖到 app/libs/ 下即可（版本号一变就该重编）。
    implementation(files("libs/engine.aar"))
    implementation("io.coil-kt:coil:2.6.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")

    // Compose：2026-10-24 起承载 Miuix 设计体系的界面（用户指定引入 miuix）
    implementation(platform("androidx.compose:compose-bom:2026.01.01"))
    implementation("androidx.activity:activity-compose:1.9.2")
    // Miuix 的 OverlayDialog 依赖 androidx.navigationevent（返回键处理）。它本来就在
    // miuix-ui 的运行时依赖里，只是不作为 api 暴露；这里仅 compileOnly 引用，
    // 不往 APK 里加任何东西，作用是给 ComposeView 补一个 LocalNavigationEventDispatcherOwner。
    compileOnly("androidx.navigationevent:navigationevent-compose:1.1.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // coil 的 Compose 扩展（与既有 coil 2.6.0 同版本，不引入新的图片加载栈）
    implementation("io.coil-kt:coil-compose:2.6.0")
    // Miuix：用户指定的设计库（github.com/compose-miuix-ui/miuix）
    // 0.9.1 = 与项目 Kotlin 2.3.21 / Compose 1.11 对齐的版本
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.1")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.1")
    implementation("top.yukonga.miuix.kmp:miuix-icons:0.9.1")
    // 身份码页要用 QR + 条码：zxing core 只做纯算法（无 Android UI 依赖，约 500KB）
    implementation("com.google.zxing:core:3.5.3")
    // 公开仓库不包含融云 SDK 与任何私信代码，也没有 self 变体。
    // 含私信的自用版只在本地构建，不对外分发。
}
