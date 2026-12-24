package io.github.rohitkasanwal2708.stopwatch.internal.report

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PrettyTest {
    @Test
    fun `json gets one value per line and every value stays as it was sent`() {
        val pretty = prettyJson("""{"a":1.50,"b":[true,null,"x,y: {z}"],"c":{},"d":[ ],"e":{"f":"q\"}"}}""")
        assertThat(pretty).isEqualTo(
            """
            {
              "a": 1.50,
              "b": [
                true,
                null,
                "x,y: {z}"
              ],
              "c": {},
              "d": [],
              "e": {
                "f": "q\"}"
              }
            }
            """.trimIndent(),
        )
    }

    @Test
    fun `a body that was cut short is laid out as far as it goes, and other text is left alone`() {
        assertThat(prettyJson("""[{"a":1},{"b":"cu""")).isEqualTo("[\n  {\n    \"a\": 1\n  },\n  {\n    \"b\": \"cu")
        assertThat(prettyJson("<html>{a:1}</html>")).isEqualTo("<html>{a:1}</html>")
        assertThat(prettyJson("")).isEmpty()
    }

    @Test
    fun `a very long line is shown in pieces and sizes read well`() {
        assertThat(linesOf("x".repeat(2_500)).map { it.length }).containsExactly(1_000, 1_000, 500).inOrder()
        assertThat(linesOf("a\nb")).containsExactly("a", "b").inOrder()
        assertThat(listOf(900L, 1_536L, 3_145_728L).map(::bytesText)).containsExactly("900 B", "1.5 KB", "3.0 MB").inOrder()
    }
}
