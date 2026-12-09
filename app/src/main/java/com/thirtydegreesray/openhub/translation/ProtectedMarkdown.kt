package com.thirtydegreesray.openhub.translation

import com.thirtydegreesray.openhub.util.MarkdownHtml
import org.commonmark.node.Block
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.LinkReferenceDefinition
import org.commonmark.node.Node
import org.commonmark.node.Text
import java.security.MessageDigest

/** 回填正文时保留 Markdown 源码中的代码、资源引用和结构。 */
internal class ProtectedMarkdown private constructor(
    private val source: String,
    private val ranges: List<IntRange>,
    private val originalStructure: List<String>,
) {
    val fragments: List<String> = ranges.map { source.substring(it) }

    fun batches(): List<Batch> = batches(listOf(this))

    internal class Batch(val text: String, private val markers: List<String>, private val prefix: String) {
        fun unpack(translated: String): List<String> {
            val actual = Regex(Regex.escape(prefix) + "[0-9]+END").findAll(translated).toList()
            require(actual.map { it.value } == markers && translated.substring(0, actual.first().range.first).isBlank()) {
                "译文遗漏或改变了段落标记"
            }
            return actual.mapIndexed { i, match ->
                val end = actual.getOrNull(i + 1)?.range?.first ?: translated.length
                val text = translated.substring(match.range.last + 1, end).trim()
                require(!text.contains(prefix)) { "译文包含无效段落标记" }
                require(text.isNotBlank() && text.none(Char::isISOControl)) { "译文包含无效段落" }
                text
            }
        }
    }

    fun restore(translations: List<String>): String {
        val result = replaceFragments(translations) { translated ->
            buildString {
                translated.forEach { char ->
                    if (char in markdownPunctuation) append('\\')
                    append(char)
                }
            }
        }
        require(structure(MarkdownHtml.parseWithSourceSpans(result)) == originalStructure) { "译文改变了 Markdown 结构" }
        return result
    }

    /** Actions 诊断按纯文本显示和复制，保留原有受保护内容。 */
    fun restorePlainText(translations: List<String>): String = replaceFragments(translations) { it }

    private fun replaceFragments(translations: List<String>, encode: (String) -> String): String {
        require(translations.size == ranges.size) { "译文段落数量与原文不一致" }
        val output = StringBuilder(source)
        ranges.zip(translations).asReversed().forEach { (range, translated) ->
            require(translated.isNotBlank() && translated.none { it.isISOControl() }) { "译文包含无效段落" }
            output.replace(range.first, range.last + 1, encode(translated.trim()))
        }
        return output.toString()
    }

    companion object {
        internal const val MAX_SOURCE_LENGTH = 48_000

        fun isTooLong(source: String) = source.length > MAX_SOURCE_LENGTH
        private const val MAX_FRAGMENT_LENGTH = 2_000
        private const val MAX_FRAGMENTS = 120
        private const val MAX_NESTING = 64
        private const val MAX_BATCH_LENGTH = 4_000
        private const val markdownPunctuation = """\`*_{}[]<>()#+-.!|>~=&:"""

        /** 将独立解析后的正文合并为长度受限的请求，并校验片段顺序。 */
        fun batches(documents: List<ProtectedMarkdown>): List<Batch> {
            val fragments = documents.flatMap { it.fragments }
            if (fragments.isEmpty()) return emptyList()
            val compact = documents.singleOrNull()?.originalStructure?.isEmpty() == true
            val markerPrefixLength = if (compact) "OH123456X".length else "OPENHUBTOKEN".length + 32
            val result = mutableListOf<Batch>()
            var start = 0
            while (start < fragments.size) {
                var end = start
                var length = 0
                while (end < fragments.size) {
                    val markerLength = markerPrefixLength + (end - start).toString().length + "END".length
                    val separatorLength = if (end == start) 1 else 2
                    val nextLength = length + markerLength + fragments[end].length + separatorLength
                    if (end > start && nextLength > MAX_BATCH_LENGTH) break
                    length = nextLength
                    end++
                }
                val batchFragments = fragments.subList(start, end)
                val prefix = markerPrefix(batchFragments, compact)
                val markers = batchFragments.indices.map { "$prefix${it}END" }
                val text = batchFragments.indices.joinToString("\n") { "${markers[it]}\n${batchFragments[it]}" }
                result.add(Batch(text, markers, prefix))
                start = end
            }
            return result
        }

        private fun markerPrefix(fragments: List<String>, compact: Boolean): String {
            val input = fragments.joinToString("\u0000")
            val sha256 = MessageDigest.getInstance("SHA-256")
            var attempt = 0
            while (true) {
                val digest = sha256.digest((input + '\u0000' + attempt).toByteArray(Charsets.UTF_8))
                val nonce = digest.take(if (compact) 3 else 16).joinToString("") { "%02x".format(it) }
                val prefix = if (compact) "OH${nonce}X" else "OPENHUB${nonce}TOKEN"
                if (fragments.none { it.contains(prefix) }) return prefix
                attempt++
            }
        }

        fun createPlainText(source: String): ProtectedMarkdown {
            require(source.length <= MAX_FRAGMENT_LENGTH && '\u0000' !in source) {
                "纯文本选区超过翻译范围"
            }
            val ranges = buildList {
                Regex("[^\\p{Cc}]+").findAll(source).forEach { line -> addProseRanges(line.value, line.range.first) }
            }
            require(ranges.isNotEmpty()) { "纯文本中没有可翻译的片段" }
            return ProtectedMarkdown(source, ranges, emptyList())
        }

        private fun MutableList<IntRange>.addProseRanges(text: String, offset: Int) {
            fun addProse(start: Int, end: Int) {
                val piece = text.substring(start, end)
                if (piece.any(Char::isLetter)) {
                    val first = offset + start + piece.indexOfFirst { !it.isWhitespace() }
                    val last = offset + start + piece.indexOfLast { !it.isWhitespace() }
                    add(first..last)
                }
            }
            var start = 0
            for (protected in ProtectedDescription.protectedPattern.findAll(text)) {
                addProse(start, protected.range.first)
                start = protected.range.last + 1
            }
            addProse(start, text.length)
        }

        fun create(source: String, allowEmpty: Boolean = false): ProtectedMarkdown {
            require(!isTooLong(source) && '\u0000' !in source) { "Markdown 输入超出支持范围" }
            val parsed = MarkdownHtml.parseWithSourceSpans(source)
            val ranges = buildList {
                fun collect(node: Node, depth: Int) {
                    require(depth <= MAX_NESTING) { "Markdown 嵌套过深" }
                    // 整段保留含 HTML 的行内容器，避免改写标签之间的结构化数据。
                    if (node is Link || node is Image || node is HtmlBlock ||
                        node.children().any { it is HtmlInline }) return
                    if (node is Text) {
                        val span = node.sourceSpans.singleOrNull() ?: return
                        val raw = source.substring(span.inputIndex, span.inputIndex + span.length)
                        if (raw == node.literal && raw.length in 1..MAX_FRAGMENT_LENGTH && raw.any(Char::isLetter) &&
                            raw.none { it == '{' || it == '}' || it == '<' || it.isISOControl() } &&
                            '`' !in raw
                        ) {
                            addProseRanges(raw, span.inputIndex)
                        }
                        return
                    }
                    node.children().forEach { collect(it, depth + 1) }
                }
                collect(parsed, 0)
            }.sortedBy(IntRange::first)
            require(ranges.size <= MAX_FRAGMENTS && (allowEmpty || ranges.isNotEmpty()) &&
                ranges.zipWithNext().none { (a, b) -> a.last >= b.first }) {
                "Markdown 中可翻译的段落数量超出范围"
            }
            return ProtectedMarkdown(source, ranges, structure(parsed))
        }

        private fun structure(root: Node): List<String> = buildList {
            fun visit(node: Node, depth: Int) {
                require(depth <= MAX_NESTING) { "Markdown 嵌套过深" }
                val entry = when (node) {
                    is Link -> "link:${node.destination}\n${node.title}"
                    is Image -> "image:${node.destination}\n${node.title}"
                    is LinkReferenceDefinition -> "ref:${node.label}\n${node.destination}\n${node.title}"
                    is Text -> "text"
                    else -> if (node is Block) node.toString() else node.javaClass.name
                }
                add(entry)
                node.children().forEach { visit(it, depth + 1) }
                add("/")
            }
            visit(root, 0)
        }

        private fun Node.children(): Sequence<Node> = generateSequence(firstChild) { it.next }
    }
}
