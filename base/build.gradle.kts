plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// Providers.exec makes the configuration cache recheck HEAD after a commit or checkout.
val gitCommit = providers.exec {
    workingDir(rootDir.parentFile)
    commandLine("git", "rev-parse", "--short=7", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.get().trim().ifEmpty { "unknown" }
extra["reveraVersionName"] = providers.gradleProperty("appVersionName").orElse("1.1.0-beta.4").get()
extra["reveraVersionCode"] = providers.gradleProperty("appVersionCode").orElse("100106").get().toInt()
extra["reveraGitCommit"] = gitCommit
