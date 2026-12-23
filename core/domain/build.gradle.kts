import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/*
 * Kotlin Multiplatform: the same code runs on Android (through the JVM target) and iOS.
 * iOS targets build on a Mac (Xcode); see docs/IOS_PLAN.md.
 */
plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    iosArm64()
    iosSimulatorArm64()
    jvmToolchain(17)

    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            api(libs.kotlinx.coroutines.core)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
