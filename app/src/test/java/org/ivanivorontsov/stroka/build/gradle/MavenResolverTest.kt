package org.ivanivorontsov.stroka.build.gradle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** Разрешение без сети: фиктивный репозиторий в памяти. */
class MavenResolverTest {
    private val repo = "https://repo.test/"
    private fun pom(g: String, a: String, v: String, deps: String = "", extra: String = "", packaging: String = "jar") =
        """<project><groupId>$g</groupId><artifactId>$a</artifactId><version>$v</version><packaging>$packaging</packaging>$extra<dependencies>$deps</dependencies></project>"""
    private fun dep(g: String, a: String, v: String?, scope: String = "compile", more: String = "") =
        "<dependency><groupId>$g</groupId><artifactId>$a</artifactId>${v?.let { "<version>$it</version>" } ?: ""}<scope>$scope</scope>$more</dependency>"

    private fun resolver(files: Map<String, String>) = MavenResolver(listOf(repo), Files.createTempDirectory("m2").toFile(), true, {}) { url ->
        val path = url.removePrefix(repo)
        files[path]?.toByteArray() ?: if (path.endsWith(".jar") || path.endsWith(".aar")) {
            val base = path.substringBeforeLast('.')
            if (files.containsKey("$base.pom") && files["$base.pom"]!!.contains(if (path.endsWith(".aar")) "<packaging>aar" else "<packaging>jar")) "PK".toByteArray() else null
        } else null
    }

    @Test fun transitiveHighestVersionWinsAndScopes() {
        val files = mapOf(
            "a/app/1.0/app-1.0.pom" to pom("a", "app", "1.0", dep("b", "lib", "1.0") + dep("c", "util", "1.0") + dep("t", "test", "1", "test")),
            "b/lib/1.0/lib-1.0.pom" to pom("b", "lib", "1.0", dep("c", "util", "2.0") + dep("o", "opt", "1", more = "<optional>true</optional>"), packaging = "aar"),
            "c/util/1.0/util-1.0.pom" to pom("c", "util", "1.0", dep("d", "old", "1.0")),
            "c/util/2.0/util-2.0.pom" to pom("c", "util", "2.0", dep("d", "new", "1.0")),
            "d/new/1.0/new-1.0.pom" to pom("d", "new", "1.0"),
            "d/old/1.0/old-1.0.pom" to pom("d", "old", "1.0"),
        )
        val r = resolver(files)
        val out = r.resolve(listOf(MavenResolver.Req("a", "app", "1.0"))).map { it.toString() }.toSet()
        r.close()
        assertTrue(out.toString(), "c:util:2.0" in out)
        assertTrue(out.toString(), "d:new:1.0" in out)
        assertTrue("устаревшая ветка не должна попадать: $out", out.none { it.startsWith("d:old") })
        assertTrue(out.none { it.startsWith("t:test") || it.startsWith("o:opt") })
        assertEquals(setOf("a:app:1.0", "b:lib:1.0", "c:util:2.0", "d:new:1.0"), out)
    }

    @Test fun parentPropertiesAndBomImport() {
        val files = mapOf(
            "p/parent/3/parent-3.pom" to """<project><groupId>p</groupId><artifactId>parent</artifactId><version>3</version><packaging>pom</packaging>
                <properties><x.version>5.1</x.version></properties>
                <dependencyManagement><dependencies>${dep("y", "managed", "7.0")}
                <dependency><groupId>bom</groupId><artifactId>bom</artifactId><version>1</version><type>pom</type><scope>import</scope></dependency>
                </dependencies></dependencyManagement></project>""",
            "bom/bom/1/bom-1.pom" to """<project><groupId>bom</groupId><artifactId>bom</artifactId><version>1</version><packaging>pom</packaging>
                <dependencyManagement><dependencies>${dep("z", "fromBom", "9")}</dependencies></dependencyManagement></project>""",
            "k/child/1/child-1.pom" to """<project><parent><groupId>p</groupId><artifactId>parent</artifactId><version>3</version></parent>
                <artifactId>child</artifactId><dependencies>${dep("x", "x", "\${x.version}")}${dep("y", "managed", null)}${dep("z", "fromBom", null)}
                ${dep("q", "q", "1", more = "<exclusions><exclusion><groupId>r</groupId><artifactId>r</artifactId></exclusion></exclusions>")}</dependencies></project>""",
            "x/x/5.1/x-5.1.pom" to pom("x", "x", "5.1"),
            "y/managed/7.0/managed-7.0.pom" to pom("y", "managed", "7.0"),
            "z/fromBom/9/fromBom-9.pom" to pom("z", "fromBom", "9"),
            "q/q/1/q-1.pom" to pom("q", "q", "1", dep("r", "r", "1")),
            "r/r/1/r-1.pom" to pom("r", "r", "1"),
        )
        val r = resolver(files)
        val out = r.resolve(listOf(MavenResolver.Req("k", "child", "1"))).map { it.toString() }.toSet()
        r.close()
        assertTrue(out.toString(), "x:x:5.1" in out)
        assertTrue(out.toString(), "y:managed:7.0" in out)
        assertTrue(out.toString(), "z:fromBom:9" in out)
        assertTrue("exclusion: $out", out.none { it.startsWith("r:r") })
    }

    @Test fun gradleModuleMetadataRedirectsToAndroidVariant() {
        val module = """{"formatVersion":"1.1","variants":[
            {"name":"metadataApiElements","attributes":{"org.gradle.category":"library","org.gradle.usage":"kotlin-metadata","org.jetbrains.kotlin.platform.type":"common"}},
            {"name":"releaseRuntimeElements-published","attributes":{"org.gradle.category":"library","org.gradle.usage":"java-runtime","org.jetbrains.kotlin.platform.type":"androidJvm"},
             "available-at":{"url":"../../lib-android/2.8.0/lib-android-2.8.0.module","group":"g","module":"lib-android","version":"2.8.0"}},
            {"name":"jvmRuntimeElements-published","attributes":{"org.gradle.category":"library","org.gradle.usage":"java-runtime","org.jetbrains.kotlin.platform.type":"jvm"},
             "available-at":{"url":"x","group":"g","module":"lib-jvm","version":"2.8.0"}}]}"""
        val android = """{"formatVersion":"1.1","variants":[{"name":"releaseRuntimeElements","attributes":{"org.gradle.category":"library","org.gradle.usage":"java-runtime","org.jetbrains.kotlin.platform.type":"androidJvm"},
            "dependencies":[{"group":"h","module":"dep","version":{"requires":"1.0"}}],
            "dependencyConstraints":[{"group":"h","module":"dep","version":{"requires":"1.5"}}],
            "files":[{"name":"lib-android-2.8.0.aar","url":"lib-android-2.8.0.aar"}]}]}"""
        val files = mapOf(
            "g/lib/2.8.0/lib-2.8.0.module" to module,
            "g/lib-android/2.8.0/lib-android-2.8.0.module" to android,
            "g/lib-android/2.8.0/lib-android-2.8.0.aar" to "PK",
            "h/dep/1.0/dep-1.0.pom" to pom("h", "dep", "1.0"),
            "h/dep/1.5/dep-1.5.pom" to pom("h", "dep", "1.5"),
        )
        val r = resolver(files)
        val res = r.resolve(listOf(MavenResolver.Req("g", "lib", "2.8.0")))
        r.close()
        val out = res.map { it.toString() }.toSet()
        assertEquals(setOf("g:lib-android:2.8.0", "h:dep:1.5"), out)
        assertEquals("aar", res.first { it.name == "lib-android" }.ext)
    }
}
