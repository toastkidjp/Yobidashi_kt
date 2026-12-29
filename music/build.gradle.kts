/*
 * Copyright (c) 2021 toastkidjp.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompany this distribution.
 * The Eclipse Public License is available at http://www.eclipse.org/legal/epl-v10.html.
 */
import com.android.build.gradle.tasks.GenerateBuildConfig
import property.BuildTool

plugins {
  id("com.android.library")
  id("org.jetbrains.kotlinx.kover")
  alias(libraries.plugins.composeCompiler)
}
//TODO apply(from = "../jacoco.gradle.kts")

android {
    namespace = "jp.toastkid.media"

    compileSdkVersion(BuildTool.compileSdk)

    defaultConfig {
        minSdk = BuildTool.minSdk
    }

    buildFeatures {
        compose = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

tasks.withType<GenerateBuildConfig> {
    isEnabled = false
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation(project(path = ":lib"))
    implementation(project(path = ":ui"))

    implementation(libraries.coreKtx)

    // Compose dependencies.
    implementation(libraries.composeMaterial3)
    implementation(libraries.composeFoundation)
    implementation(libraries.lifecycleRuntimeKtx)
    implementation(libraries.activityCompose)

    implementation("androidx.media3:media3-ui:1.11.2")

    implementation(libraries.timber)
    implementation(libraries.coroutines)

    testImplementation(testLibraries.junit)
    testImplementation(testLibraries.mockK)
    testImplementation(testLibraries.robolectric)
    testImplementation(testLibraries.coroutines)
}