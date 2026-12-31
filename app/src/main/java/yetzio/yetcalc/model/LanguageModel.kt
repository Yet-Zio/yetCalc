package yetzio.yetcalc.model

import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Runs a small language model on the processor of the phone, without the internet. It reads up to [MAX_TOKENS] pieces of text and remembers what it
 * has read, so that a question after the same beginning is fast.
 */
class LanguageModel(file: File) : Closeable {
    private val source = ModelFile(file)
    val tokenizer: Tokenizer
    private val layers: List<Layer>
    private val embedding: Tensor
    private val output: Tensor
    private val outputNorm: FloatArray
    private val width: Int
    private val heads: Int
    private val keyHeads: Int
    private val headSize: Int
    private val epsilon: Float
    /** Whether the pairs that are turned lie next to each other, or in two halves. */
    private val turnsNeighbors: Boolean
    /** Whether the model writes down its thoughts first, unless it is told not to. */
    val canThink: Boolean
    private val cosines: FloatArray
    private val sines: FloatArray

    private val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, MOST_THREADS)
    private val pool = Executors.newFixedThreadPool(threads) { work -> Thread(work, "model").apply { isDaemon = true } }
    private val scratch = object : ThreadLocal<Array<ByteArray>>() {
        override fun initialValue() = arrayOf(ByteArray(0), ByteArray(0))
    }

    private class Layer(
        val attentionNorm: FloatArray, val query: Tensor, val key: Tensor, val value: Tensor, val out: Tensor,
        val queryBias: FloatArray?, val keyBias: FloatArray?, val valueBias: FloatArray?, val queryNorm: FloatArray?, val keyNorm: FloatArray?,
        val feedNorm: FloatArray, val gate: Tensor, val up: Tensor, val down: Tensor, val keys: FloatArray, val values: FloatArray
    )

    init {
        try {
            val kind = source.text("general.architecture")
            if (kind !in listOf("llama", "qwen2", "qwen3")) throw ModelException("kind $kind")
            fun size(name: String) = source.number("$kind.$name").toInt()
            tokenizer = Tokenizer(source)
            width = size("embedding_length")
            heads = size("attention.head_count")
            keyHeads = source.numberOrNull("$kind.attention.head_count_kv")?.toInt() ?: heads
            headSize = source.numberOrNull("$kind.attention.key_length")?.toInt() ?: (width / heads)
            epsilon = source.number("$kind.attention.layer_norm_rms_epsilon").toFloat()
            turnsNeighbors = kind == "llama"
            canThink = kind == "qwen3"
            embedding = source.tensor("token_embd.weight")
            output = source.tensorOrNull("output.weight") ?: embedding
            outputNorm = floats(source.tensor("output_norm.weight"))
            layers = List(size("block_count")) { i ->
                fun part(name: String) = source.tensor("blk.$i.$name.weight")
                fun extra(name: String) = source.tensorOrNull("blk.$i.$name")?.let(::floats)
                Layer(
                    floats(part("attn_norm")), part("attn_q"), part("attn_k"), part("attn_v"), part("attn_output"),
                    extra("attn_q.bias"), extra("attn_k.bias"), extra("attn_v.bias"), extra("attn_q_norm.weight"), extra("attn_k_norm.weight"),
                    floats(part("ffn_norm")), part("ffn_gate"), part("ffn_up"), part("ffn_down"),
                    FloatArray(MAX_TOKENS * keyHeads * headSize), FloatArray(MAX_TOKENS * keyHeads * headSize)
                )
            }
            val base = source.numberOrNull("$kind.rope.freq_base")?.toDouble() ?: 10000.0
            cosines = FloatArray(MAX_TOKENS * headSize / 2) { i -> cos((i / (headSize / 2)) * base.pow(-2.0 * (i % (headSize / 2)) / headSize)).toFloat() }
            sines = FloatArray(MAX_TOKENS * headSize / 2) { i -> sin((i / (headSize / 2)) * base.pow(-2.0 * (i % (headSize / 2)) / headSize)).toFloat() }
        } catch (e: ModelException) {
            source.close()
            throw e
        } catch (_: RuntimeException) {
            source.close()
            throw ModelException("damaged")
        } catch (e: OutOfMemoryError) {
            source.close()
            throw e
        }
    }

    // ---- Reading and writing ----

    private var read = IntArray(0)

    /** Is told after every token how much of a longer text was read, from 0 to 1. */
    var onRead: ((Float) -> Unit)? = null

    /** Reads [tokens] and returns how likely every token is to come next. What was read before and is the same is not read again. */
    fun next(tokens: IntArray): FloatArray {
        if (tokens.isEmpty() || tokens.size > MAX_TOKENS) throw ModelException("too long")
        var known = 0
        while (known < read.size && known < tokens.size - 1 && read[known] == tokens[known]) known++
        read = read.copyOf(known)
        var chances = FloatArray(0)
        for (place in known until tokens.size) {
            if (Thread.currentThread().isInterrupted) throw CancellationException()
            val state = step(tokens[place], place)
            read = tokens.copyOf(place + 1)
            // While writing, there is only one new token at a time
            if (tokens.size - known > 1) onRead?.invoke((place - known + 1f) / (tokens.size - known))
            if (place == tokens.size - 1) {
                normalize(state, 0, width, outputNorm)
                chances = FloatArray(output.rows).also { multiply(output, state, it) }
            }
        }
        return chances
    }

    /** Saves what was read, because reading the same text takes a while every time. */
    fun saveState(file: File) {
        val size = read.size * keyHeads * headSize
        try {
            DataOutputStream(file.outputStream().buffered(1 shl 16)).use { output ->
                output.writeInt(read.size)
                read.forEach(output::writeInt)
                output.writeInt(size)
                for (layer in layers) for (numbers in listOf(layer.keys, layer.values)) for (i in 0 until size) output.writeFloat(numbers[i])
                output.writeInt(END_MARK)
            }
        } catch (_: IOException) {
            // Only saves time
            file.delete()
        }
    }

    /** Returns false if [file] does not contain the state after [tokens]. */
    fun loadState(file: File, tokens: IntArray): Boolean {
        if (!file.exists()) return false
        try {
            DataInputStream(file.inputStream().buffered(1 shl 16)).use { input ->
                val size = tokens.size * keyHeads * headSize
                if (input.readInt() != tokens.size || tokens.any { it != input.readInt() } || input.readInt() != size) return false
                read = IntArray(0)
                for (layer in layers) for (numbers in listOf(layer.keys, layer.values)) for (i in 0 until size) numbers[i] = input.readFloat()
                if (input.readInt() != END_MARK) return false
            }
        } catch (_: IOException) {
            return false
        }
        read = tokens
        return true
    }

    /** Continues [tokens] with the most likely text until the end, a line break or [most] tokens. */
    fun write(tokens: IntArray, most: Int, onText: (String) -> Unit = {}): String {
        val written = ArrayList<Int>()
        while (written.size < most && tokens.size + written.size < MAX_TOKENS) {
            val chances = next(tokens + written)
            val best = chances.indices.maxBy { chances[it] }
            if (best in tokenizer.end) break
            written += best
            val text = tokenizer.decode(written)
            if ('\n' in text) break
            onText(text)
        }
        return tokenizer.decode(written)
    }

    // ---- One token through all layers ----

    private fun step(token: Int, place: Int): FloatArray {
        val x = row(embedding, token)
        val h = FloatArray(width)
        val q = FloatArray(heads * headSize)
        val mixed = FloatArray(heads * headSize)
        val group = heads / keyHeads
        for (layer in layers) {
            x.copyInto(h)
            normalize(h, 0, width, layer.attentionNorm)
            val k = FloatArray(keyHeads * headSize)
            val v = FloatArray(keyHeads * headSize)
            multiply(layer.query, h, q)
            multiply(layer.key, h, k)
            multiply(layer.value, h, v)
            layer.queryBias?.let { add(q, it) }
            layer.keyBias?.let { add(k, it) }
            layer.valueBias?.let { add(v, it) }
            for (head in 0 until heads) {
                layer.queryNorm?.let { normalize(q, head * headSize, headSize, it) }
                turn(q, head * headSize, place)
            }
            for (head in 0 until keyHeads) {
                layer.keyNorm?.let { normalize(k, head * headSize, headSize, it) }
                turn(k, head * headSize, place)
            }
            val stride = keyHeads * headSize
            k.copyInto(layer.keys, place * stride)
            v.copyInto(layer.values, place * stride)

            for (head in 0 until heads) {
                val from = head * headSize
                val offset = head / group * headSize
                val weights = FloatArray(place + 1) { p -> dot(q, from, layer.keys, p * stride + offset, headSize) / sqrt(headSize.toFloat()) }
                val top = weights.max()
                var sum = 0f
                for (p in weights.indices) { weights[p] = exp(weights[p] - top); sum += weights[p] }
                mixed.fill(0f, from, from + headSize)
                for (p in weights.indices) {
                    val weight = weights[p] / sum
                    val at = p * stride + offset
                    for (i in 0 until headSize) mixed[from + i] += weight * layer.values[at + i]
                }
            }
            multiply(layer.out, mixed, h)
            add(x, h)

            x.copyInto(h)
            normalize(h, 0, width, layer.feedNorm)
            val gate = FloatArray(layer.gate.rows)
            val up = FloatArray(layer.up.rows)
            multiply(layer.gate, h, gate)
            multiply(layer.up, h, up)
            for (i in gate.indices) up[i] *= gate[i] / (1 + exp(-gate[i]))
            multiply(layer.down, up, h)
            add(x, h)
        }
        return x
    }

    private fun add(to: FloatArray, more: FloatArray) { for (i in to.indices) to[i] += more[i] }

    private fun dot(a: FloatArray, from: Int, b: FloatArray, start: Int, size: Int): Float {
        var sum = 0f
        for (i in 0 until size) sum += a[from + i] * b[start + i]
        return sum
    }

    private fun normalize(x: FloatArray, from: Int, size: Int, weights: FloatArray) {
        val factor = 1 / sqrt(dot(x, from, x, from, size) / size + epsilon)
        for (i in 0 until size) x[from + i] *= factor * weights[i]
    }

    /** Turns pairs of numbers by an angle that depends on the place in the text. */
    private fun turn(x: FloatArray, from: Int, place: Int) {
        val half = headSize / 2
        for (i in 0 until half) {
            val a = if (turnsNeighbors) from + 2 * i else from + i
            val b = if (turnsNeighbors) a + 1 else a + half
            val c = cosines[place * half + i]
            val s = sines[place * half + i]
            val first = x[a]
            x[a] = first * c - x[b] * s
            x[b] = first * s + x[b] * c
        }
    }

    // ---- Tables of numbers ----

    private fun row(table: Tensor, index: Int): FloatArray {
        val bytes = ByteArray(table.rowBytes)
        table.data.duplicate().apply { position(index * table.rowBytes) }.get(bytes)
        if (table.storage == Storage.Q4_K || table.storage == Storage.Q6_K) return FloatArray(table.columns).also { numbers ->
            val open = ByteArray(256)
            for (block in 0 until table.columns / 256) {
                val at = block * table.storage.bytes
                if (table.storage == Storage.Q4_K) {
                    open4(bytes, at, open)
                    for (i in 0 until 256) numbers[block * 256 + i] = half(short(bytes, at)) * scale4(bytes, at, i / 32) * open[i] - half(short(bytes, at + 2)) * lowest4(bytes, at, i / 32)
                } else {
                    open6(bytes, at, open)
                    for (i in 0 until 256) numbers[block * 256 + i] = half(short(bytes, at + 208)) * bytes[at + 192 + i / 16] * open[i]
                }
            }
        }
        return FloatArray(table.columns) { i ->
            when (table.storage) {
                Storage.Q4_K, Storage.Q6_K -> 0f
                Storage.F32 -> Float.fromBits(short(bytes, 4 * i) and 0xFFFF or (short(bytes, 4 * i + 2) shl 16))
                Storage.F16 -> half(short(bytes, 2 * i))
                Storage.Q8_0 -> half(short(bytes, i / 32 * 34)) * bytes[i / 32 * 34 + 2 + i % 32]
                Storage.Q4_0 -> {
                    val byte = bytes[i / 32 * 18 + 2 + i % 16].toInt()
                    half(short(bytes, i / 32 * 18)) * ((if (i % 32 < 16) byte and 15 else byte shr 4 and 15) - 8)
                }
            }
        }
    }

    private fun floats(table: Tensor) = row(table, 0)

    /** The result is [table] times [x]. The rows are shared between the threads. */
    private fun multiply(table: Tensor, x: FloatArray, result: FloatArray) {
        val columns = table.columns
        val isBlocked = table.storage != Storage.F32 && table.storage != Storage.F16
        // Whole numbers are much faster to multiply, so x is rounded in blocks like the table
        val whole = ByteArray(if (isBlocked) columns else 0)
        val factors = FloatArray(if (isBlocked) columns / 32 else 0)
        for (block in factors.indices) {
            var top = 0f
            for (i in block * 32 until block * 32 + 32) top = maxOf(top, kotlin.math.abs(x[i]))
            if (top == 0f) continue
            factors[block] = top / 127
            for (i in block * 32 until block * 32 + 32) whole[i] = (x[i] * 127 / top).roundToInt().toByte()
        }
        val part = (table.rows + threads - 1) / threads
        val work = (0 until table.rows step part).map { first ->
            Callable { rows(table, x, whole, factors, first, minOf(first + part, table.rows), result) }
        }
        if (work.size == 1) work[0].call() else pool.invokeAll(work).forEach { it.get() }
    }

    private fun rows(table: Tensor, x: FloatArray, whole: ByteArray, factors: FloatArray, first: Int, end: Int, result: FloatArray) {
        val buffers = scratch.get()!!
        val size = table.rowBytes
        // Several rows at once, because every access to the file has its price
        val batch = maxOf(1, 32_768 / size)
        if (buffers[0].size < size * batch) buffers[0] = ByteArray(size * batch)
        if (buffers[1].isEmpty()) buffers[1] = ByteArray(256)
        val bytes = buffers[0]
        val open = buffers[1]
        val data = table.data.duplicate()
        var row = first
        while (row < end) {
            val count = minOf(batch, end - row)
            data.position(row * size)
            data.get(bytes, 0, count * size)
            for (r in 0 until count) result[row + r] = when (table.storage) {
                Storage.Q8_0 -> dot8(bytes, r * size, whole, factors)
                Storage.Q4_0 -> dot4(bytes, r * size, whole, factors, open)
                Storage.Q4_K -> dot4K(bytes, r * size, whole, factors, open)
                Storage.Q6_K -> dot6K(bytes, r * size, whole, factors, open)
                Storage.F16 -> { var sum = 0f; for (i in 0 until table.columns) sum += half(short(bytes, r * size + 2 * i)) * x[i]; sum }
                Storage.F32 -> { var sum = 0f; for (i in 0 until table.columns) sum += Float.fromBits(short(bytes, r * size + 4 * i) and 0xFFFF or (short(bytes, r * size + 4 * i + 2) shl 16)) * x[i]; sum }
            }
            row += count
        }
    }

    private fun dot8(bytes: ByteArray, from: Int, x: ByteArray, factors: FloatArray): Float {
        var sum = 0f
        for (block in factors.indices) {
            val at = from + block * 34
            sum += total(bytes, at + 2, x, block * 32) * half(short(bytes, at)) * factors[block]
        }
        return sum
    }

    private fun dot4(bytes: ByteArray, from: Int, x: ByteArray, factors: FloatArray, open: ByteArray): Float {
        var sum = 0f
        for (block in factors.indices) {
            val at = from + block * 18
            for (i in 0 until 16) {
                val byte = bytes[at + 2 + i].toInt()
                open[i] = ((byte and 15) - 8).toByte()
                open[i + 16] = ((byte shr 4 and 15) - 8).toByte()
            }
            sum += total(open, 0, x, block * 32) * half(short(bytes, at)) * factors[block]
        }
        return sum
    }

    // The K kinds have large blocks of 256 numbers with several factors

    private fun open4(bytes: ByteArray, at: Int, open: ByteArray) {
        for (part in 0 until 4) for (i in 0 until 32) {
            val byte = bytes[at + 16 + part * 32 + i].toInt()
            open[part * 64 + i] = (byte and 15).toByte()
            open[part * 64 + 32 + i] = (byte shr 4 and 15).toByte()
        }
    }

    // Eight factors and eight lowest values with 6 bits each are packed into 12 bytes
    private fun scale4(bytes: ByteArray, at: Int, i: Int): Int =
        if (i < 4) bytes[at + 4 + i].toInt() and 63 else (bytes[at + 8 + i].toInt() and 15) or (bytes[at + i].toInt() shr 6 and 3 shl 4)

    private fun lowest4(bytes: ByteArray, at: Int, i: Int): Int =
        if (i < 4) bytes[at + 8 + i].toInt() and 63 else (bytes[at + 8 + i].toInt() shr 4 and 15) or (bytes[at + 4 + i].toInt() shr 6 and 3 shl 4)

    private fun open6(bytes: ByteArray, at: Int, open: ByteArray) {
        for (part in 0 until 2) {
            val low = at + part * 64
            val high = at + 128 + part * 32
            val to = part * 128
            for (i in 0 until 32) {
                val first = bytes[low + i].toInt()
                val second = bytes[low + 32 + i].toInt()
                val more = bytes[high + i].toInt()
                open[to + i] = ((first and 15 or (more and 3 shl 4)) - 32).toByte()
                open[to + 32 + i] = ((second and 15 or (more shr 2 and 3 shl 4)) - 32).toByte()
                open[to + 64 + i] = ((first shr 4 and 15 or (more shr 4 and 3 shl 4)) - 32).toByte()
                open[to + 96 + i] = ((second shr 4 and 15 or (more shr 6 and 3 shl 4)) - 32).toByte()
            }
        }
    }

    private fun dot4K(bytes: ByteArray, from: Int, x: ByteArray, factors: FloatArray, open: ByteArray): Float {
        var sum = 0f
        for (block in 0 until factors.size / 8) {
            val at = from + block * 144
            open4(bytes, at, open)
            val scale = half(short(bytes, at))
            val lowest = half(short(bytes, at + 2))
            for (i in 0 until 8) {
                val start = block * 256 + i * 32
                var all = 0
                for (j in 0 until 32) all += x[start + j]
                sum += (total(open, i * 32, x, start) * scale * scale4(bytes, at, i) - all * lowest * lowest4(bytes, at, i)) * factors[block * 8 + i]
            }
        }
        return sum
    }

    private fun dot6K(bytes: ByteArray, from: Int, x: ByteArray, factors: FloatArray, open: ByteArray): Float {
        var sum = 0f
        for (block in 0 until factors.size / 8) {
            val at = from + block * 210
            open6(bytes, at, open)
            val scale = half(short(bytes, at + 208))
            for (i in 0 until 16) {
                val start = i * 16
                var part = 0
                for (j in 0 until 16) part += open[start + j] * x[block * 256 + start + j]
                sum += part * scale * bytes[at + 192 + i] * factors[block * 8 + i / 2]
            }
        }
        return sum
    }

    private fun total(a: ByteArray, from: Int, b: ByteArray, start: Int): Int {
        var sum = 0
        for (i in 0 until 32) sum += a[from + i] * b[start + i]
        return sum
    }

    private fun short(bytes: ByteArray, at: Int): Int = bytes[at].toInt() and 0xFF or (bytes[at + 1].toInt() shl 8)

    override fun close() {
        pool.shutdownNow()
        source.close()
    }

    companion object {
        const val MAX_TOKENS = 512
        private const val END_MARK = 0x79657443
        internal var MOST_THREADS = 4

        /** A number with 16 bits. */
        internal fun half(bits: Int): Float {
            val sign = bits and 0x8000 shl 16
            val exponent = bits shr 10 and 31
            val rest = bits and 1023
            return when (exponent) {
                0 -> (if (sign != 0) -1 else 1) * rest * 5.9604645E-8f
                31 -> Float.fromBits(sign or 0x7F800000 or (rest shl 13))
                else -> Float.fromBits(sign or (exponent + 112 shl 23) or (rest shl 13))
            }
        }
    }
}
