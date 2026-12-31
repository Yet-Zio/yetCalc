package yetzio.yetcalc.model

import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** A file that is no model, or one that this app cannot run. */
class ModelException(message: String) : IOException(message)

/** How the numbers of a tensor are stored. A block holds [values] numbers in [bytes] bytes. */
enum class Storage(val id: Int, val values: Int, val bytes: Int) {
    F32(0, 1, 4), F16(1, 1, 2), Q4_0(2, 32, 18), Q8_0(8, 32, 34), Q4_K(12, 256, 144), Q6_K(14, 256, 210)
}

/** A table of [rows] rows with [columns] numbers each. Vectors have one row. */
class Tensor(val storage: Storage, val columns: Int, val rows: Int, val data: ByteBuffer) {
    val rowBytes = columns / storage.values * storage.bytes
}

/**
 * Reads language models in the GGUF format. The numbers stay in the file and are mapped into memory, so that Android can drop
 * them when it needs the space.
 */
class ModelFile(file: File) : Closeable {
    val info = HashMap<String, Any>()
    private val tensors = HashMap<String, Tensor>()
    private val access = RandomAccessFile(file, "r")

    init {
        try {
            read()
        } catch (e: ModelException) {
            access.close()
            throw e
        } catch (_: EOFException) {
            access.close()
            throw ModelException("incomplete")
        } catch (_: RuntimeException) {
            // Impossible sizes and types of a damaged file
            access.close()
            throw ModelException("damaged")
        }
    }

    fun tensor(name: String): Tensor = tensors[name] ?: throw ModelException("missing $name")
    fun tensorOrNull(name: String): Tensor? = tensors[name]
    fun text(name: String): String = info[name] as? String ?: throw ModelException("missing $name")
    fun number(name: String): Number = info[name] as? Number ?: throw ModelException("missing $name")
    fun numberOrNull(name: String): Number? = info[name] as? Number

    private class Header(val name: String, val sizes: List<Long>, val type: Int, val offset: Long)

    private fun read() {
        val input = Reader(access.channel)
        if (input.int() != 0x46554747 || input.int() !in 2..3) throw ModelException("not a model")
        val tensorCount = input.long().also { require(it in 1..5000) }
        val infoCount = input.long().also { require(it in 0..5000) }
        repeat(infoCount.toInt()) {
            val name = input.text()
            info[name] = input.value(input.int())
        }
        val headers = List(tensorCount.toInt()) { Header(input.text(), List(input.int().also { require(it in 1..4) }) { input.long() }, input.int(), input.long()) }
        val alignment = (info["general.alignment"] as? Number)?.toLong() ?: 32L
        val start = (input.position + alignment - 1) / alignment * alignment
        for (header in headers) {
            val storage = Storage.entries.find { it.id == header.type } ?: throw ModelException("storage ${header.type}")
            val columns = header.sizes[0]
            val rows = header.sizes.drop(1).fold(1L, Long::times)
            require(columns in 1..1_000_000 && rows in 1..1_000_000 && columns % storage.values == 0L)
            val size = columns / storage.values * storage.bytes * rows
            if (start + header.offset + size > access.length()) throw ModelException("incomplete")
            val data = access.channel.map(FileChannel.MapMode.READ_ONLY, start + header.offset, size).order(ByteOrder.LITTLE_ENDIAN)
            tensors[header.name] = Tensor(storage, columns.toInt(), rows.toInt(), data)
        }
    }

    override fun close() = access.close()

    private class Reader(private val channel: FileChannel) {
        private val buffer = ByteBuffer.allocate(1 shl 16).order(ByteOrder.LITTLE_ENDIAN).apply { limit(0) }
        val position get() = channel.position() - buffer.remaining()

        private fun need(count: Int): ByteBuffer {
            if (buffer.remaining() < count) {
                buffer.compact()
                while (buffer.position() < count) if (channel.read(buffer) < 0) throw EOFException()
                buffer.flip()
            }
            return buffer
        }

        fun int() = need(4).int
        fun long() = need(8).long

        fun text(): String {
            val length = long().also { require(it in 0..10_000_000) }.toInt()
            val bytes = ByteArray(length)
            var done = 0
            while (done < length) {
                val part = minOf(length - done, 4096)
                need(part).get(bytes, done, part)
                done += part
            }
            return String(bytes, Charsets.UTF_8)
        }

        fun value(type: Int): Any = when (type) {
            0, 1, 7 -> need(1).get().toInt()
            2, 3 -> need(2).short.toInt()
            4, 5 -> int()
            6 -> need(4).float
            8 -> text()
            9 -> {
                val item = int()
                val count = long().also { require(it in 0..2_000_000) }.toInt()
                List(count) { value(item) }
            }
            10, 11 -> long()
            12 -> need(8).double
            else -> throw ModelException("type $type")
        }
    }
}
