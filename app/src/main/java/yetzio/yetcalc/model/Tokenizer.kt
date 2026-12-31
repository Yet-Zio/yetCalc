package yetzio.yetcalc.model

/** Cuts text into the pieces that a model knows, and joins them again. For models with byte pairs, which are most small ones. */
class Tokenizer(file: ModelFile) {
    private val pieces: List<String>
    private val ids: Map<String, Int>
    private val ranks: Map<String, Int>
    private val special: Map<String, Int>
    private val pattern: Regex
    val end: Set<Int>

    init {
        if (file.text("tokenizer.ggml.model") != "gpt2") throw ModelException("tokenizer")
        @Suppress("UNCHECKED_CAST")
        pieces = file.info["tokenizer.ggml.tokens"] as? List<String> ?: throw ModelException("tokenizer")
        ids = HashMap<String, Int>(pieces.size * 2).apply { pieces.forEachIndexed { i, piece -> put(piece, i) } }
        @Suppress("UNCHECKED_CAST")
        val merges = file.info["tokenizer.ggml.merges"] as? List<String> ?: throw ModelException("tokenizer")
        ranks = HashMap<String, Int>(merges.size * 2).apply { merges.forEachIndexed { i, pair -> put(pair, i) } }
        special = listOf("<|im_start|>", "<|im_end|>", "<|endoftext|>", "<think>", "</think>").mapNotNull { name -> ids[name]?.let { name to it } }.toMap()
        end = setOfNotNull(file.numberOrNull("tokenizer.ggml.eos_token_id")?.toInt(), special["<|im_end|>"], special["<|endoftext|>"])
        pattern = Regex(
            if (file.info["tokenizer.ggml.pre"] == "qwen2") "(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\\r\\n\\p{L}\\p{N}]?\\p{L}+|\\p{N}| ?[^\\s\\p{L}\\p{N}]+[\\r\\n]*|\\s*[\\r\\n]+|\\s+(?!\\S)|\\s+"
            else "'s|'t|'re|'ve|'m|'ll|'d| ?\\p{L}+|\\p{N}| ?[^\\s\\p{L}\\p{N}]+|\\s+(?!\\S)|\\s+"
        )
    }

    /** With [withMarks], the marks between the turns of a chat are read as such. Text of the user must not contain any. */
    fun encode(text: String, withMarks: Boolean = false): IntArray {
        val result = ArrayList<Int>()
        var rest = text
        while (rest.isNotEmpty()) {
            val mark = if (withMarks) special.keys.mapNotNull { name -> rest.indexOf(name).takeIf { it >= 0 }?.let { it to name } }.minByOrNull { it.first } else null
            val plain = if (mark == null) rest else rest.substring(0, mark.first)
            for (match in pattern.findAll(plain)) addWord(match.value, result)
            if (mark == null) break
            result += special.getValue(mark.second)
            rest = rest.substring(mark.first + mark.second.length)
        }
        return result.toIntArray()
    }

    private fun addWord(word: String, result: MutableList<Int>) {
        val parts = word.toByteArray().map { BYTE_LETTERS[it.toInt() and 0xFF].toString() }.toMutableList()
        while (parts.size > 1) {
            var best = Int.MAX_VALUE
            var at = -1
            for (i in 0 until parts.size - 1) {
                val rank = ranks["${parts[i]} ${parts[i + 1]}"] ?: continue
                if (rank < best) { best = rank; at = i }
            }
            if (at < 0) break
            parts[at] = parts[at] + parts[at + 1]
            parts.removeAt(at + 1)
        }
        parts.mapNotNullTo(result) { ids[it] }
    }

    fun decode(tokens: List<Int>): String {
        val letters = tokens.filter { it !in end }.joinToString("") { pieces[it] }
        return String(ByteArray(letters.length) { i -> (LETTER_BYTES[letters[i]] ?: '?'.code).toByte() }, Charsets.UTF_8)
    }

    private companion object {
        // Every byte is written as a letter that can be seen
        val BYTE_LETTERS = CharArray(256).also { letters ->
            var next = 256
            for (byte in 0..255) letters[byte] = if (byte in 33..126 || byte in 161..172 || byte in 174..255) byte.toChar() else (next++).toChar()
        }
        val LETTER_BYTES = BYTE_LETTERS.withIndex().associate { (byte, letter) -> letter to byte }
    }
}
