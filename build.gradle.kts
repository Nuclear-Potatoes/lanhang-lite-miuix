plugins {
    // 第 171 轮：AGP 8.13.2 → 9.5.3（Gradle 同步升到 9.9.4）。
    // 起因：miuix 0.9.5-rc08 依赖 compose 1.13，而 compose 1.13 的 AAR 元数据写着
    // minAndroidGradlePluginVersion=9.1.0 / minCompileMinorSdk=1，AGP 8 直接拒收。
    id("com.android.application") version "9.5.3" apply false
    // engine 闭源模块是 Android Library，需要单独声明（版本与 application 插件对齐）
    id("com.android.library") version "9.5.3" apply false
    // AGP 9 起 Kotlin 编译由「内置 Kotlin」接管，不再 apply kotlin-android。
    // 这里只把 KGP 2.5.0 放到构建 classpath（apply false），用来把内置 Kotlin 的
    // 编译器版本抬到 2.5.0 —— miuix 0.9.5 的 class 是 Kotlin 2.5.0 元数据，低版本读不了。
    id("org.jetbrains.kotlin.android") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
