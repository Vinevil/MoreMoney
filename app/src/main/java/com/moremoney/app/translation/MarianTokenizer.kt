package com.moremoney.app.translation

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** SentencePiece Unigram tokenizer for the two bundled OPUS-MT models. */
internal class MarianTokenizer(
    source: InputStream,
    target: InputStream,
    vocabularyJson: String,
    private val eosTokenId: Long,
    private val padTokenId: Long,
) {
    private val vocabulary = JSONObject(vocabularyJson).let { json ->
        json.keys().asSequence().associateWith { json.getLong(it) }
    }
    private val tokensById = arrayOfNulls<String>(vocabulary.size).apply {
        vocabulary.forEach { (token, id) ->
            require(id in 0 until size.toLong()) { "Invalid Marian token ID: $id" }
            this[id.toInt()] = token
        }
    }
    private val unknown = vocabulary.getValue("<unk>")
    private val sourceModel = SentencePieceModel.read(source)
    private val targetControl = SentencePieceModel.read(target).pieces.asSequence()
        .filter { it.type == PieceType.CONTROL }.map { it.text }.toSet()
    private val trie = PieceNode().apply {
        for (piece in sourceModel.pieces) {
            if (piece.type != PieceType.NORMAL) continue
            var node = this
            for (character in piece.text) node = node.addChild(character)
            node.piece = piece
        }
    }
    private val unknownScore = sourceModel.pieces.asSequence()
        .filter { it.type == PieceType.NORMAL }.minOf { it.score } - 10f

    init {
        require(vocabulary["</s>"] == eosTokenId && vocabulary["<pad>"] == padTokenId) {
            "Marian configuration and vocabulary disagree on special tokens"
        }
    }

    fun encode(text: String): LongArray {
        val normalized = sourceModel.normalizer.normalize(text)
        if (normalized.isEmpty()) return longArrayOf(eosTokenId)

        val scores = FloatArray(normalized.length + 1) { Float.NEGATIVE_INFINITY }
        val previous = IntArray(normalized.length + 1)
        val known = BooleanArray(normalized.length + 1)
        scores[0] = 0f
        fun add(start: Int, end: Int, score: Float, isKnown: Boolean) {
            val candidate = scores[start] + score
            if (candidate > scores[end]) {
                scores[end] = candidate
                previous[end] = start
                known[end] = isKnown
            }
        }

        var start = 0
        while (start < normalized.length) {
            val nextCharacter = start + Character.charCount(normalized.codePointAt(start))
            var hasSingleCharacterPiece = false
            var cursor = start
            var node = trie
            while (cursor < normalized.length) {
                node = node.children?.get(normalized[cursor]) ?: break
                cursor++
                val piece = node.piece ?: continue
                add(start, cursor, piece.score, true)
                if (cursor == nextCharacter) hasSingleCharacterPiece = true
            }
            if (!hasSingleCharacterPiece) add(start, nextCharacter, unknownScore, false)
            start = nextCharacter
        }

        // SentencePiece coalesces consecutive unknown code points before Marian's ID lookup.
        val reversed = LongArray(normalized.length + 1)
        var count = 0
        var end = normalized.length
        while (end > 0) {
            val pieceEnd = end
            val mergeUnknown = !known[end]
            end = previous[end]
            while (mergeUnknown && end > 0 && !known[end]) end = previous[end]
            val piece = normalized.substring(end, pieceEnd)
            reversed[count++] = vocabulary[piece] ?: unknown
        }
        return LongArray(count + 1) { index ->
            if (index == count) eosTokenId else reversed[count - 1 - index]
        }
    }

    fun decode(ids: LongArray): String = buildString {
        for (id in ids) {
            if (id == eosTokenId) break
            if (id == padTokenId || id == unknown || id !in 0 until tokensById.size.toLong()) continue
            val token = tokensById[id.toInt()] ?: continue
            if (token !in targetControl) append(token)
        }
    }.replace(WORD_BOUNDARY, ' ').trim()

    companion object {
        fun open(modelDir: File, eosTokenId: Long, padTokenId: Long): MarianTokenizer =
            modelDir.resolve("source.spm").inputStream().use { source ->
                modelDir.resolve("target.spm").inputStream().use { target ->
                    MarianTokenizer(source, target, modelDir.resolve("vocab.json").readText(), eosTokenId, padTokenId)
                }
            }
    }
}

private const val WORD_BOUNDARY = '\u2581'

private object PieceType {
    const val NORMAL = 1
    const val CONTROL = 3
}

private data class SentencePiece(val text: String, val score: Float, val type: Int)

private class PieceNode {
    var piece: SentencePiece? = null
    var children: MutableMap<Char, PieceNode>? = null
        private set

    fun addChild(character: Char): PieceNode {
        val branches = children ?: HashMap<Char, PieceNode>().also { children = it }
        return branches.getOrPut(character) { PieceNode() }
    }
}

private data class SentencePieceModel(val pieces: List<SentencePiece>, val normalizer: SentencePieceNormalizer) {
    companion object {
        fun read(input: InputStream): SentencePieceModel {
            val pieces = mutableListOf<SentencePiece>()
            var normalizer = SentencePieceNormalizer()
            var whitespaceSuffix = false
            // Field numbers are from SentencePiece's ModelProto and TrainerSpec.
            ProtoReader(input.readBytes()).fields { field, wire ->
                when (field) {
                    1 -> pieces += readPiece(message())
                    2 -> message().fields { trainerField, trainerWire ->
                        when (trainerField) {
                            3 -> require(varint() == 1L) { "Marian tokenizer requires a Unigram model" }
                            24 -> whitespaceSuffix = varint() != 0L
                            35 -> require(varint() == 0L) { "Marian tokenizer does not use byte fallback" }
                            else -> skip(trainerWire)
                        }
                    }
                    3 -> normalizer = readNormalizer(message())
                    else -> skip(wire)
                }
            }
            require(pieces.isNotEmpty()) { "Empty SentencePiece model" }
            return SentencePieceModel(pieces, normalizer.copy(whitespaceSuffix = whitespaceSuffix))
        }

        private fun readPiece(reader: ProtoReader): SentencePiece {
            var text = ""
            var score = 0f
            var type = PieceType.NORMAL
            reader.fields { field, wire ->
                when (field) {
                    1 -> text = string()
                    2 -> score = Float.fromBits(fixedInt())
                    3 -> type = varint().toInt()
                    else -> skip(wire)
                }
            }
            require(text.isNotEmpty()) { "Empty SentencePiece vocabulary entry" }
            return SentencePiece(text, score, type)
        }

        private fun readNormalizer(reader: ProtoReader): SentencePieceNormalizer {
            var characters: PrecompiledCharsMap? = null
            var dummyPrefix = true
            var trimWhitespace = true
            var escapeWhitespace = true
            reader.fields { field, wire ->
                when (field) {
                    2 -> characters = bytes().takeIf { it.isNotEmpty() }?.let(::PrecompiledCharsMap)
                    3 -> dummyPrefix = varint() != 0L
                    4 -> trimWhitespace = varint() != 0L
                    5 -> escapeWhitespace = varint() != 0L
                    else -> skip(wire)
                }
            }
            return SentencePieceNormalizer(characters, dummyPrefix, trimWhitespace, escapeWhitespace)
        }
    }
}

private data class SentencePieceNormalizer(
    val characters: PrecompiledCharsMap? = null,
    val dummyPrefix: Boolean = true,
    val trimWhitespace: Boolean = true,
    val escapeWhitespace: Boolean = true,
    val whitespaceSuffix: Boolean = false,
) {
    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val input = text.toByteArray(Charsets.UTF_8)
        val space = if (escapeWhitespace) WORD_BOUNDARY else ' '
        val output = StringBuilder(text.length + 1)
        if (dummyPrefix && !whitespaceSuffix) output.append(space)
        var previousWasSpace = trimWhitespace
        var cursor = 0
        while (cursor < input.size) {
            val match = characters?.readPrefix(input, cursor)
            val width = match?.width ?: utf8Width(input[cursor])
            val normalized = match?.value ?: String(input, cursor, width, Charsets.UTF_8)
            cursor += width
            val chunk = if (previousWasSpace) normalized.trimStart(' ') else normalized
            if (chunk.isEmpty()) continue
            output.append(if (escapeWhitespace) chunk.replace(' ', space) else chunk)
            previousWasSpace = trimWhitespace && chunk.endsWith(' ')
        }
        if (trimWhitespace) while (output.isNotEmpty() && output.last() == space) output.deleteCharAt(output.lastIndex)
        if (dummyPrefix && whitespaceSuffix && (output.isNotEmpty() || !trimWhitespace)) output.append(space)
        return output.toString()
    }

    private fun utf8Width(first: Byte): Int = when (first.toInt() and 0xff) {
        in 0x00..0x7f -> 1
        in 0xc0..0xdf -> 2
        in 0xe0..0xef -> 3
        else -> 4
    }
}

/** Model-provided nmt_nfkc mappings are a Darts double-array trie over UTF-8 bytes. */
private class PrecompiledCharsMap(private val data: ByteArray) {
    private val trie: IntArray
    private val strings: Int

    init {
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val trieBytes = buffer.int
        require(trieBytes >= 4 && trieBytes % 4 == 0 && trieBytes < buffer.remaining()) {
            "Invalid SentencePiece normalization map"
        }
        trie = IntArray(trieBytes / 4) { buffer.int }
        strings = buffer.position()
    }

    data class Match(val width: Int, val value: String)

    fun readPrefix(text: ByteArray, start: Int): Match? {
        var node = offset(trie[0])
        var width = 0
        var match = -1
        for (index in start until text.size) {
            val key = text[index].toInt() and 0xff
            val unit = trie.getOrNull(node xor key) ?: break
            if (unit and 0x800000ff.toInt() != key) break
            node = node xor key xor offset(unit)
            if (unit and (1 shl 8) != 0) {
                match = trie[node] and Int.MAX_VALUE
                width = index - start + 1
            }
        }
        if (match < 0) return null
        val from = strings + match
        require(from in strings until data.size) { "Invalid SentencePiece normalization offset" }
        var end = from
        while (end < data.size && data[end] != 0.toByte()) end++
        return Match(width, String(data, from, end - from, Charsets.UTF_8))
    }

    private fun offset(unit: Int): Int = (unit ushr 10) shl ((unit and (1 shl 9)) ushr 6)
}

/** Reads only the protobuf wire types used in SentencePiece ModelProto. */
private class ProtoReader(
    private val data: ByteArray,
    private var cursor: Int = 0,
    private val end: Int = data.size,
) {
    fun fields(read: ProtoReader.(number: Int, wire: Int) -> Unit) {
        while (cursor < end) {
            val tag = varint().toInt()
            require(tag > 0) { "Invalid SentencePiece protobuf field" }
            read(tag ushr 3, tag and 7)
        }
    }

    fun varint(): Long {
        var value = 0L
        for (shift in 0..63 step 7) {
            val next = data[advance(1)].toInt() and 0xff
            value = value or ((next and 0x7f).toLong() shl shift)
            if (next < 0x80) return value
        }
        throw IllegalArgumentException("Invalid SentencePiece protobuf varint")
    }

    fun fixedInt(): Int {
        val start = advance(4)
        return ByteBuffer.wrap(data, start, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    fun message(): ProtoReader {
        val size = varint().toInt()
        val start = advance(size)
        return ProtoReader(data, start, start + size)
    }

    fun bytes(): ByteArray {
        val size = varint().toInt()
        val start = advance(size)
        return data.copyOfRange(start, start + size)
    }

    fun string(): String = bytes().toString(Charsets.UTF_8)

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> advance(8)
            2 -> advance(varint().toInt())
            5 -> advance(4)
            else -> throw IllegalArgumentException("Unsupported SentencePiece protobuf wire type: $wire")
        }
    }

    private fun advance(size: Int): Int {
        require(size >= 0 && size <= end - cursor) { "Truncated SentencePiece protobuf" }
        val start = cursor
        cursor += size
        return start
    }
}
