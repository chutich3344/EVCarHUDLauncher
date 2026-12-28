plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.lane.dualtest"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.lane.dualtest.glass39"
        minSdk = 28
        targetSdk = 34
        versionCode = 10
        versionName = "3.9.0-glass"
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

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
}
android.testOptions.unitTests.isIncludeAndroidResources = true
dependencies {
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.robolectric:robolectric:4.14.1")
}
tasks.withType<Test>().configureEach {
    if (System.getenv("GITHUB_ACTIONS") == "true") {
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    }
    testLogging { events("passed","failed");exceptionFormat=org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
