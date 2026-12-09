package com.thirtydegreesray.openhub.translation

import java.util.UUID

/** 保护简介中的链接、代码及 GitHub 引用，译文丢失标记时拒绝展示。 */
internal class ProtectedDescription private constructor(
    val text: String,
    private val prefix: String,
    private val values: List<String>,
) {
    fun restore(translated: String): String {
        var output = translated
        values.forEachIndexed { index, value ->
            val marker = "$prefix${index}END"
            require(output.indexOf(marker) >= 0 && output.indexOf(marker) == output.lastIndexOf(marker)) {
                "译文未保留受保护内容"
            }
            output = output.replace(marker, value)
        }
        require(!output.contains(prefix)) { "译文包含未知标记" }
        return output
    }

    companion object {
        internal val protectedPattern = Regex(
            """(?s)```.*?```|`[^`\n]+`|https?://[^\s<>]+|(?<![\w@])@[A-Za-z0-9-]+|""" +
                """(?<!\w)#[0-9]+|(?<![A-Za-z0-9])[A-Fa-f0-9]{64}(?![A-Za-z0-9])|""" +
                """(?<![A-Za-z0-9])[A-Fa-f0-9]{40}(?![A-Za-z0-9])|""" +
                """(?<![A-Za-z0-9_])(?:[A-Za-z]:\\|/|\./|\.\./)[A-Za-z0-9_.-]+(?:[/\\][A-Za-z0-9_.-]+)*|""" +
                """\b[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*\b""",
        )

        fun create(source: String): ProtectedDescription {
            require(source.length <= 2_000 && !source.contains('\n') && !source.contains('\r') && !source.contains('<') &&
                source.count { it == '`' } % 2 == 0 && !source.contains("```") &&
                !source.contains('{') && !source.contains('}')) { "简介包含暂不支持的结构化内容" }
            var prefix: String
            do { prefix = "OPENHUB${UUID.randomUUID().toString().replace("-", "")}TOKEN" } while (source.contains(prefix))
            val values = mutableListOf<String>()
            val text = protectedPattern.replace(source) { match ->
                val marker = "$prefix${values.size}END"
                values.add(match.value)
                marker
            }
            return ProtectedDescription(text, prefix, values)
        }
    }
}
