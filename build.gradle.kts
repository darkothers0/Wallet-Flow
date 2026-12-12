// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

val hasReleaseSigning = !System.getenv("STORE_PASSWORD").isNullOrBlank() &&
  !System.getenv("KEY_PASSWORD").isNullOrBlank() &&
  file(System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks").exists()

tasks.register<Copy>("exportReadmeApk") {
  if (hasReleaseSigning) {
    dependsOn(":app:assembleRelease")
    from(layout.projectDirectory.file("app/build/outputs/apk/release/app-release.apk"))
  } else {
    dependsOn(":app:assembleDebug")
    from(layout.projectDirectory.file("app/build/outputs/apk/debug/app-debug.apk"))
  }
  into(layout.projectDirectory.dir("releases"))
  rename { "WalletFlow-v1.0.apk" }
}
