package com.moremoney.app.translation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxTensorLike
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.BreakIterator
import java.util.Locale

/** One direction of the packaged Marian NMT model, owned by the serial inference queue. */
internal class MarianEngine private constructor(
    private val environment: OrtEnvironment,
    private val encoder: OrtSession,
    private val decoder: OrtSession,
    private val tokenizer: MarianTokenizer,
    private val config: ModelConfig,
) : AutoCloseable {
    private val cacheInputs = decoder.inputNames.filter { it.startsWith("past_key_values.") }
        .associateWith { "present." + it.removePrefix("past_key_values.") }
    private val cachedOutputs = cacheInputs.filterKeys { ".decoder." in it }.values.toSet() + "logits"

    init {
        require(encoder.inputNames == setOf("input_ids", "attention_mask"))
        require(decoder.inputNames == cacheInputs.keys + setOf(
            "input_ids", "encoder_attention_mask", "encoder_hidden_states", "use_cache_branch"
        ))
        require(cacheInputs.size == 4 * config.layers && decoder.outputNames.containsAll(cacheInputs.values + "logits"))
    }

    fun translate(source: String): String = buildString(source.length) {
        var start = 0
        for (match in lineBreak.findAll(source)) {
            append(translateLine(source.substring(start, match.range.first)))
            append(match.value)
            start = match.range.last + 1
        }
        append(translateLine(source.substring(start)))
    }

    private fun translateLine(line: String): String {
        val first = line.indexOfFirst { !it.isWhitespace() }
        if (first < 0) return line
        val end = line.indexOfLast { !it.isWhitespace() } + 1
        val content = line.substring(first, end)
        if (content.codePoints().noneMatch(Character::isLetter)) return line
        // Very long imported fields are divided before running the tokenizer to bound allocation.
        val ids = if (content.length <= MAX_SEGMENT_CHARS) tokenizer.encode(content) else null
        val translation = if (ids == null || ids.size > MAX_INPUT_TOKENS) {
            translateInParts(content)
        } else {
            generate(ids)?.let(tokenizer::decode)?.takeIf { it.isNotBlank() }
                ?: if (ids.size > 16) translateInParts(content) else content
        }
        return line.substring(0, first) + translation + line.substring(end)
    }

    private fun translateInParts(content: String): String {
        val midpoint = content.length / 2
        val sentences = BreakIterator.getSentenceInstance(Locale.ROOT).apply { setText(content) }
        val nearMiddle = (content.length / 4)..(content.length - content.length / 4)
        var split = sentences.preceding(midpoint + 1)
        if (split !in nearMiddle || split == 0) split = sentences.following(midpoint)
        if (split !in nearMiddle || split == content.length) {
            split = nearMiddle.filter { index -> index > 0 && index < content.length &&
                (content[index].isWhitespace() || content[index - 1] in "；;，,。!?！？") }
                .minByOrNull { kotlin.math.abs(it - midpoint) } ?: midpoint
        }
        if (split in 1 until content.length && content[split].isLowSurrogate()) split--
        if (split <= 0 || split >= content.length) return content
        val left = translateLine(content.substring(0, split))
        val right = translateLine(content.substring(split))
        val needsSpace = left.lastOrNull()?.let { it in '!'..'~' } == true &&
            right.firstOrNull()?.let { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' } == true
        return left + if (needsSpace) " $right" else right
    }

    private fun generate(source: LongArray): LongArray? = longTensor(source).use { input ->
        longTensor(LongArray(source.size) { 1L }).use { mask ->
            encoder.run(mapOf("input_ids" to input, "attention_mask" to mask)).use { encoded ->
                decodeTokens(encoded["last_hidden_state"].get() as OnnxTensor, mask)
            }
        }
    }

    private fun decodeTokens(hidden: OnnxTensor, mask: OnnxTensor): LongArray? {
        val cacheShape = longArrayOf(1, config.heads, 1, config.headSize)
        val generated = ArrayList<Long>(MAX_OUTPUT_TOKENS)
        var crossAttention: OrtSession.Result? = null
        var selfAttention: OrtSession.Result? = null
        var token = config.start
        return try {
            // The uncached branch ignores the placeholder. A non-empty dummy also works with JNI
            // versions that reject buffers with a zero-length axis.
            OnnxTensor.createTensor(environment, FloatBuffer.allocate((config.heads * config.headSize).toInt()), cacheShape).use { placeholder ->
                OnnxTensor.createTensor(environment, booleanArrayOf(false)).use { uncached ->
                    OnnxTensor.createTensor(environment, booleanArrayOf(true)).use { cached ->
                        repeat(MAX_OUTPUT_TOKENS) {
                            val inputs = LinkedHashMap<String, OnnxTensorLike>(decoder.inputNames.size)
                            inputs["encoder_attention_mask"] = mask
                            inputs["encoder_hidden_states"] = hidden
                            inputs["use_cache_branch"] = if (crossAttention == null) uncached else cached
                            for ((past, present) in cacheInputs) {
                                // The merged graph returns empty cross-attention K/V on cached steps.
                                val state = if (".encoder." in past) crossAttention else selfAttention
                                inputs[past] = if (state == null) placeholder else state[present].get() as OnnxTensorLike
                            }
                            val current = longTensor(longArrayOf(token)).use { next ->
                                inputs["input_ids"] = next
                                if (crossAttention == null) decoder.run(inputs) else decoder.run(inputs, cachedOutputs)
                            }
                            val previous = selfAttention
                            if (crossAttention == null) crossAttention = current
                            selfAttention = current
                            if (previous !== crossAttention) previous?.close()
                            token = bestToken(current["logits"].get() as OnnxTensor)
                            if (token == config.eos) return generated.toLongArray()
                            generated.add(token)
                            if (generated.endsInLoop()) return null
                        }
                        null
                    }
                }
            }
        } finally {
            try {
                if (selfAttention !== crossAttention) selfAttention?.close()
            } finally {
                crossAttention?.close()
            }
        }
    }

    private fun bestToken(logits: OnnxTensor): Long {
        val scores = logits.floatBuffer
        val vocabulary = logits.info.shape.last().toInt()
        val offset = scores.limit() - vocabulary
        var best = config.eos
        var score = Float.NEGATIVE_INFINITY
        for (id in 0 until vocabulary) {
            val candidate = scores[offset + id]
            if (id.toLong() != config.pad && candidate > score) {
                best = id.toLong()
                score = candidate
            }
        }
        return best
    }

    private fun longTensor(values: LongArray): OnnxTensor = OnnxTensor.createTensor(
        environment, LongBuffer.wrap(values), longArrayOf(1L, values.size.toLong())
    )

    override fun close() {
        encoder.use { decoder.close() }
    }

    companion object {
        private const val MAX_INPUT_TOKENS = 96
        private const val MAX_OUTPUT_TOKENS = 96
        private const val MAX_SEGMENT_CHARS = 2_048
        private val lineBreak = Regex("\\r\\n|\\r|\\n")

        fun open(modelDir: File): MarianEngine {
            val config = ModelConfig.read(modelDir)
            val tokenizer = MarianTokenizer.open(modelDir, config.eos, config.pad)
            val environment = OrtEnvironment.getEnvironment()
            return OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 2))
                options.setInterOpNumThreads(1)
                options.setMemoryPatternOptimization(false)
                val encoder = environment.createSession(File(modelDir, "encoder.onnx").absolutePath, options)
                try {
                    val decoder = environment.createSession(File(modelDir, "decoder.onnx").absolutePath, options)
                    try {
                        MarianEngine(environment, encoder, decoder, tokenizer, config)
                    } catch (failure: Throwable) {
                        runCatching { decoder.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                        throw failure
                    }
                } catch (failure: Throwable) {
                    runCatching { encoder.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                    throw failure
                }
            }
        }
    }

    private data class ModelConfig(val eos: Long, val pad: Long, val start: Long, val layers: Int, val heads: Long, val headSize: Long) {
        companion object {
            fun read(directory: File): ModelConfig {
                val json = JSONObject(File(directory, "config.json").readText())
                val heads = json.getLong("decoder_attention_heads")
                val dimensions = json.getLong("d_model")
                require(json.getLong("encoder_attention_heads") == heads && dimensions % heads == 0L)
                return ModelConfig(
                    json.getLong("eos_token_id"), json.getLong("pad_token_id"), json.getLong("decoder_start_token_id"),
                    json.getInt("decoder_layers"), heads, dimensions / heads,
                )
            }
        }
    }
}

private fun List<Long>.endsInLoop(): Boolean = (1..4).any { period ->
    size >= period * 4 && (1..period * 3).all { offset -> this[size - offset] == this[size - offset - period] }
}
