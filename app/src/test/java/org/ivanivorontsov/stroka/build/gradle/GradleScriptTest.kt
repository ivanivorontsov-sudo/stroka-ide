package org.ivanivorontsov.stroka.build.gradle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class GradleScriptTest {
    private fun tmp(): File = Files.createTempDirectory("gradle-parse").toFile()

    @Test fun groovyDslValuesAndDeps() {
        val d = tmp()
        File(d, "settings.gradle").writeText("include ':app'\n")
        File(d, "build.gradle").writeText("ext { appcompatVersion = '1.6.1' }\n")
        File(d, "gradle.properties").writeText("android.useAndroidX=true\nokhttpVersion=4.12.0\n")
        File(d, "app").mkdirs()
        File(d, "app/build.gradle").writeText("""
            apply plugin: 'com.android.application'
            def lifecycle = "2.6.2" // комментарий
            android {
                namespace 'org.test.app'
                compileSdkVersion 34
                defaultConfig {
                    applicationId "org.test.app"
                    minSdkVersion 21
                    targetSdkVersion 34
                    versionCode 12
                    versionName "1.4.2"
                    buildConfigField "String", "API", "\"https://x\""
                    resValue "string", "flavor_name", "free"
                }
                buildTypes { debug { applicationIdSuffix ".debug" } }
                /* блок
                   комментарий */
                compileOptions { sourceCompatibility JavaVersion.VERSION_17 }
            }
            dependencies {
                implementation fileTree(dir: 'libs', include: ['*.jar'])
                implementation "androidx.appcompat:appcompat:${'$'}appcompatVersion"
                implementation "androidx.lifecycle:lifecycle-runtime:${'$'}lifecycle"
                implementation group: 'com.squareup.okhttp3', name: 'okhttp', version: okhttpVersion
                implementation('com.google.code.gson:gson:2.10.1') { exclude group: 'com.google.errorprone' }
                implementation project(':core')
                testImplementation 'junit:junit:4.13.2'
            }
        """.trimIndent())
        val p = GradleProject.load(d)
        val m = p.modules.getValue(":app")
        assertTrue(m.isApp)
        assertEquals("org.test.app", m.namespace)
        assertEquals("org.test.app.debug", m.applicationId)
        assertEquals(21, m.minSdk); assertEquals(34, m.targetSdk); assertEquals(34, m.compileSdk)
        assertEquals(12, m.versionCode); assertEquals("1.4.2", m.versionName)
        assertEquals(17, m.javaVersion)
        assertEquals(Triple("String", "API", "\"https://x\""), m.buildConfigFields.single())
        assertEquals(Triple("string", "flavor_name", "free"), m.resValues.single())
        val maven = m.deps.filterIsInstance<GDep.Maven>().filter { it.conf == "implementation" }.associate { it.ga to it.version }
        assertEquals("1.6.1", maven["androidx.appcompat:appcompat"])
        assertEquals("2.6.2", maven["androidx.lifecycle:lifecycle-runtime"])
        assertEquals("4.12.0", maven["com.squareup.okhttp3:okhttp"])
        val gson = m.deps.filterIsInstance<GDep.Maven>().first { it.name == "gson" }
        assertEquals(listOf("com.google.errorprone" to null), gson.excludes)
        assertTrue(m.deps.any { it is GDep.Project && it.path == ":core" })
        assertTrue(m.deps.any { it is GDep.FileTree && it.dir == "libs" && it.include == listOf("*.jar") })
        assertTrue(m.deps.any { it is GDep.Maven && it.conf == "testImplementation" })
    }

    @Test fun ktsWithVersionCatalog() {
        val d = File(Files.createTempDirectory("kts").toFile(), "p")
        File(d, "gradle").mkdirs(); File(d, "app").mkdirs()
        File(d, "settings.gradle.kts").writeText("""
            dependencyResolutionManagement { repositories { google(); mavenCentral(); maven { url = uri("https://jitpack.io") } } }
            rootProject.name = "X"
            include(":app")
        """.trimIndent())
        File(d, "gradle/libs.versions.toml").writeText("""
            [versions]
            core = "1.13.1" # комментарий
            minSdk = "26"
            [libraries]
            androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "core" }
            compose-bom = { module = "androidx.compose:compose-bom", version = "2024.09.00" }
            ui = { module = "androidx.compose.ui:ui" }
            okio = "com.squareup.okio:okio:3.9.0"
            [bundles]
            net = [
              "okio",
              "androidx-core-ktx",
            ]
            [plugins]
            android-application = { id = "com.android.application", version = "8.7.3" }
            kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version = "2.0.21" }
        """.trimIndent())
        File(d, "app/build.gradle.kts").writeText("""
            plugins {
                alias(libs.plugins.android.application)
                kotlin("android")
            }
            android {
                namespace = "a.b"
                compileSdk = 35
                defaultConfig {
                    applicationId = "a.b.c"
                    minSdk = libs.versions.minSdk.get().toInt()
                    targetSdk = 35
                    versionCode = 2
                    versionName = "0.2"
                    manifestPlaceholders["auth"] = "a.b.provider"
                }
                buildFeatures { viewBinding = true; buildConfig = true }
            }
            dependencies {
                implementation(libs.androidx.core.ktx)
                implementation(platform(libs.compose.bom))
                implementation(libs.ui)
                implementation(libs.bundles.net)
                implementation(files("libs/x.jar"))
            }
        """.trimIndent())
        val p = GradleProject.load(d)
        val m = p.app()!!
        assertEquals("a.b.c", m.applicationId); assertEquals(26, m.minSdk); assertEquals(2, m.versionCode)
        assertTrue(m.viewBinding)
        assertTrue("org.jetbrains.kotlin.android" in m.plugins)
        assertEquals("a.b.provider", m.placeholders["auth"])
        assertTrue(p.repositories.contains("https://jitpack.io/"))
        val maven = m.deps.filterIsInstance<GDep.Maven>().map { "${it.ga}:${it.version}" }
        assertTrue(maven.toString(), "androidx.core:core-ktx:1.13.1" in maven)
        assertTrue(maven.toString(), "androidx.compose.ui:ui:null" in maven)
        assertTrue(maven.toString(), "com.squareup.okio:okio:3.9.0" in maven)
        assertEquals(2, maven.count { it.startsWith("androidx.core:core-ktx") })
        assertTrue(m.deps.any { it is GDep.Platform && it.name == "compose-bom" && it.version == "2024.09.00" })
        assertTrue(m.deps.any { it is GDep.Files && it.paths == listOf("libs/x.jar") })
    }

    @Test fun unsupportedFeaturesAreReported() {
        val d = Files.createTempDirectory("unsup").toFile()
        File(d, "settings.gradle.kts").writeText("include(\":app\")")
        File(d, "app").mkdirs()
        File(d, "app/build.gradle.kts").writeText("""
            plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("com.google.devtools.ksp"); id("org.jetbrains.kotlin.plugin.compose") }
            android { namespace = "x"; buildFeatures { compose = true }; externalNativeBuild { cmake { path = file("CMakeLists.txt") } } }
            dependencies { ksp("androidx.room:room-compiler:2.6.1"); annotationProcessor("com.github.bumptech.glide:compiler:4.16.0") }
        """.trimIndent())
        val p = GradleProject.load(d)
        val probs = GradleApkBuilder.unsupported(p, p.app()!!)
        val all = probs.joinToString("\n")
        assertTrue(all, all.contains("Compose"))
        assertTrue(all, all.contains("KSP"))
        assertTrue(all, all.contains("NDK"))
        assertTrue(all, all.contains("annotationProcessor"))
    }

    @Test fun versionCompare() {
        val c = VersionCmp
        assertTrue(c.compare("1.10.0", "1.9.0") > 0)
        assertTrue(c.compare("1.7.0", "1.7.0-alpha01") > 0)
        assertTrue(c.compare("1.7.0-rc01", "1.7.0-beta02") > 0)
        assertTrue(c.compare("2.0.0", "2.0") == 0 || c.compare("2.0.0", "2.0") > 0)
        assertEquals(0, c.compare("1.2.3", "1.2.3"))
    }

    @Test fun globAndBlocks() {
        assertTrue(GradleApkBuilder.globMatch("*.jar", "a.jar"))
        assertTrue(GradleApkBuilder.globMatch("**/*.aar", "x/y/b.aar"))
        val root = GradleScript.parse("android {\n buildTypes {\n getByName(\"debug\") {\n isDebuggable = true\n }\n }\n}")
        assertEquals(listOf("isDebuggable = true"), root.block("android", "buildTypes", "debug")!!.statements())
    }
}
