import com.android.build.api.variant.impl.VariantOutputImpl
import java.util.Properties

plugins {
    id("com.android.application")
    // 第 171 轮（AGP 9）：内置 Kotlin 接管 Kotlin 编译，不再 apply org.jetbrains.kotlin.android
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
val appVersionName = "2.0.0"

/**
 * 自用版（self）的更新源：私有仓库 + 只读 token。
 *
 * 写在**本机** `local.properties`（已被 .gitignore 忽略，不会进公开仓库）：
 * ```
 * lanhangSelfRepo=Nuclear-Potatoes/lanhang-lite-miuix-self
 * lanhangSelfToken=github_pat_xxx
 * ```
 * 没配置时 self 版的检查更新直接按「已是最新」处理，不会去碰公开仓库，
 * 也就不会把自用版用户引到公开的分支上。
 */
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val selfUpdateRepo = localProps.getProperty("lanhangSelfRepo").orEmpty().trim()
val selfUpdateToken = localProps.getProperty("lanhangSelfToken").orEmpty().trim()
/** 第 119 轮：国内可选的 GitHub API 中转前缀（如 https://gh-proxy.com），留空则直连 */
val selfUpdateProxy = localProps.getProperty("lanhangSelfProxy").orEmpty().trim().trimEnd('/')

android {
    namespace = "com.lanhang.miuix"
    compileSdk = 37
    // compose 1.13.x / androidx core 1.19 的 AAR 元数据要求更高的 compileSdk 次版本，
    // 37.1 仍被拒（有依赖要 37.2），故直接取 37.2
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.lanhang.miuix"
        minSdk = 26
        targetSdk = 35
        versionCode = 98
        versionName = appVersionName
        // 私信引入的融云 SDK 每个 ABI 都带一份 ~9MB 的 libRongIMLib.so；x86（32 位模拟器）
        // 没有真实设备，去掉省 9MB。arm64 + armeabi-v7a 覆盖真机，x86_64 覆盖模拟器。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    // 三版本拆分（2026-12）：
    //   self  = 自用版，含私信 / 通讯录 / 好友 / 私信通知设置（带融云 AAR）
    //   plain = 保守版，去掉以上全部融云相关内容，保留工作圈与工作圈互动消息
    //   demo  = 演示版，独立包名、无需登录、全部数据走本地测试数据，不连云端
    // self / plain 包名、应用名完全一致，只靠 APK 文件名区分 → 不能同机共存；
    // demo 用独立 applicationId，可与前两者同机共存。
    flavorDimensions += "edition"
    productFlavors {
        create("self") {
            dimension = "edition"
            buildConfigField("boolean", "DEMO", "false")
            // 检查更新走本机配置的私有仓库（见 UpdateSource）
            buildConfigField("String", "SELF_UPDATE_REPO", "\"$selfUpdateRepo\"")
            buildConfigField("String", "SELF_UPDATE_TOKEN", "\"$selfUpdateToken\"")
            buildConfigField("String", "SELF_UPDATE_PROXY", "\"$selfUpdateProxy\"")
        }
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
        // 第 171 轮（AGP 9）：demo 变体用 resValue 改应用名，AGP 9 起该特性需显式开启
        resValues = true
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
    // 第 171 轮：miuix 0.9.5-rc08 依赖 org.jetbrains.compose 1.13.0 → androidx compose 1.13.x，
    // BOM 必须同步抬到 2026.12.00（内含 compose 1.13.1 / material3 1.5.0），否则各模块版本错位。
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.activity:activity-compose:1.9.2")
    // Miuix 的 OverlayDialog 依赖 androidx.navigationevent（返回键处理）。它本来就在
    // miuix-ui 的运行时依赖里，只是不作为 api 暴露；这里仅 compileOnly 引用，
    // 不往 APK 里加任何东西，作用是给 ComposeView 补一个 LocalNavigationEventDispatcherOwner。
    // 第 171 轮：miuix 0.9.5 自身引用的是 1.2.0，这里对齐。
    compileOnly("androidx.navigationevent:navigationevent-compose:1.2.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // coil 的 Compose 扩展（与既有 coil 2.6.0 同版本，不引入新的图片加载栈）
    implementation("io.coil-kt:coil-compose:2.6.0")
    // Miuix：用户指定的设计库（github.com/compose-miuix-ui/miuix）
    // 第 171 轮：0.9.1 → 0.9.5-rc08（Maven 上无正式版，rc08 是 2026-12-30 最新）。
    // 0.9.5-rc03 起 miuix-icons / miuix-glass-icons 已删除，图标统一走 miuix-icons-symbol，
    // 用法由 `top.yukonga.miuix.kmp.icon.extended.X` 改为 `MiuixIcons.Symbol.X`。
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.5-rc08")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol:0.9.5-rc08")
    // 第 161 轮：Nexio 课程表二级菜单的液态玻璃材质（kyant0 backdrop 2.0.0，
    // 与项目 Kotlin 2.3.21 / Compose 1.11 对齐；Nexio 的 LiquidGlassDropdownMenu 直接基于它）
    implementation("io.github.kyant0:backdrop:2.0.0")
    // 身份码页要用 QR + 条码：zxing core 只做纯算法（无 Android UI 依赖，约 500KB）
    implementation("com.google.zxing:core:3.5.3")
    // 私信：融云 IMLib（用户 2026-10-26 同意接入）。只用 im_lib 的收发能力，
    // 界面全部自绘 Miuix，不用 IMKit 那套 Activity；聊天室/位置/讨论组/客服/公众号
    // 这几个子模块本项目用不到，排除掉免得白占体积。
    // 版本必须是学校私有云那一代：官方客户端（蓝航 1.0.14）内置的是 IMLib **2.9.19**
    // （反编译 BuildVar.SDK_VERSION），5.21.4 连学校 navi 服务器会被判 token 无效
    // （实测 RC_CONN_TOKEN_INCORRECT）。2.9.24 是 Maven 上同一代的最后一版，AAR 自带全部 so。
    // 用本地打过补丁的 AAR（不走 maven）：
    //  ① 版本必须是学校私有云那一代 —— 官方客户端（蓝航 1.0.14）内置 IMLib **2.9.19**
    //     （反编译 BuildVar.SDK_VERSION），5.x/4.x 连学校 navi 服务器会被判 token 无效；
    //  ② 2.9 的 io.rong.common.WakeLockUtils.startNextHeartbeat 用 flags=0 建 PendingIntent，
    //     targetSdk 31+ 必抛异常，而它就挂在「连接成功」回调里 → :ipc 进程一连上就崩。
    //     补丁把该方法改成空实现（它只是 AlarmManager 心跳兜底，本项目不接推送）。
    //  ③ 走本地 AAR 还顺手避开了它 POM 里 com.android.support:support-compat:26.1.0
    //     和 androidx.core 重名（Duplicate class）的问题。
    // 只有自用版（self）打包融云 AAR；保守版（plain）不含任何 io.rong 代码
    "selfImplementation"(files("libs/im_lib-2.9.24-patched.aar"))
    // 2026-10-26 第二轮：小米推送（MiPush）已放弃（用户要求改用普通通知），
    // 不再依赖 com.xiaomi.mipush.sdk:mipush，清单里也没有它的组件。
    // 现在的做法见 im/ImNotify.kt：App 在后台时用系统通知（NotificationChannel + NotificationCompat）提示新私信。
}
