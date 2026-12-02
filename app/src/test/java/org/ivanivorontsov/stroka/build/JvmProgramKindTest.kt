package org.ivanivorontsov.stroka.build

import org.junit.Assert.assertEquals
import org.junit.Test

class JvmProgramKindTest {
    @Test fun detectsKinds() {
        assertEquals(JvmProgram.Kind.CONSOLE, JvmProgram.kind("a.kt", "fun main() { println(1) }"))
        assertEquals(JvmProgram.Kind.CONSOLE, JvmProgram.kind("A.java", "class A { public static void main(String[] a) {} }"))
        assertEquals(JvmProgram.Kind.ANDROID_ACTIVITY, JvmProgram.kind("M.kt", "class M : AppCompatActivity() { }"))
        assertEquals(JvmProgram.Kind.ANDROID_ACTIVITY, JvmProgram.kind("M.java", "public class M extends Activity { }"))
        assertEquals(JvmProgram.Kind.NONE, JvmProgram.kind("u.kt", "fun f() = 1"))
        assertEquals(JvmProgram.Kind.NONE, JvmProgram.kind("x.py", "fun main("))
    }
}
