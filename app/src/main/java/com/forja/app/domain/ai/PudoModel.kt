package com.forja.app.domain.ai

import com.forja.app.domain.LocalCoach
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.sqrt

/** Un tema posible y qué tan seguro está el modelo (0 a 1). */
data class Guess(val topic: String, val p: Float)

/**
 * El modelo propio de Forja para entender de qué le hablas a Pudo. Viene dentro de la app, corre en el teléfono y no escribe texto:
 * solo elige un tema. Se entrena con herramientas/pudo/entrenar.py, que hace exactamente este mismo cálculo.
 */
class PudoModel private constructor(
    private val topics: List<String>, private val bias: FloatArray, private val scale: FloatArray, private val weights: Array<ByteArray>, private val buckets: Int, private val letters: Float,
    private val fixes: Map<String, String>, private val exact: Map<String, List<String>>, private val starts: List<Pair<String, String>>,
) {
    private fun hash(s: String): Int { var v = 0x811c9dc5.toInt(); for (c in s) { v = (v xor c.code) * 0x01000193 }; return (v.toLong() and 0xffffffffL).mod(buckets.toLong()).toInt() }

    fun words(message: String): List<String> = LocalCoach.plain(message).replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("(.)\\1{2,}"), "$1").split(" ").filter { it.isNotEmpty() }.flatMap { (fixes[it] ?: it).split(" ") }

    private fun meanings(w: String): List<String> = (exact[w].orEmpty() + starts.filter { w.startsWith(it.first) }.map { it.second }).distinct().sorted()

    /** Señales del mensaje (palabras, conceptos, pares y trozos) con su peso. */
    private fun features(words: List<String>): Map<Int, Float> {
        val strong = HashSet<String>(); val soft = HashSet<String>()
        val seen = words.flatMap { meanings(it) }.distinct().sorted()
        seen.forEachIndexed { i, a -> strong += "m$a"; for (k in i + 1 until seen.size) strong += "p$a ${seen[k]}" }
        words.map { meanings(it).firstOrNull() ?: it }.zipWithNext { a, b -> strong += "o$a $b" }
        for (w in words) { strong += "w$w"; val t = "<$w>"; for (n in 3..5) for (i in 0..t.length - n) soft += "c" + t.substring(i, i + n) }
        val seq = listOf("<") + words + ">"
        seq.zipWithNext { a, b -> strong += "b$a $b" }
        for (i in 0..seq.size - 3) strong += "t${seq[i]} ${seq[i + 1]} ${seq[i + 2]}"
        val norm = sqrt(strong.size + soft.size * letters * letters); val out = HashMap<Int, Float>()
        for (x in strong) out.merge(hash(x), 1 / norm, Float::plus)
        for (x in soft) out.merge(hash(x), letters / norm, Float::plus)
        return out
    }

    /** Temas del más al menos probable. Vacío si el mensaje no tiene palabras. */
    fun read(message: String): List<Guess> {
        val words = words(message); if (words.isEmpty()) return emptyList()
        val f = features(words)
        val z = FloatArray(topics.size) { t -> var sum = 0f; val w = weights[t]; for ((i, v) in f) sum += w[i] * v; bias[t] + sum * scale[t] }
        val top = z.max(); val e = z.map { exp((it - top).toDouble()) }; val total = e.sum()
        return topics.indices.map { Guess(topics[it], (e[it] / total).toFloat()) }.sortedByDescending { it.p }
    }

    companion object {
        fun load(input: InputStream): PudoModel = DataInputStream(input.buffered(1 shl 16)).use { d ->
            fun text() = ByteArray(d.readUnsignedByte()).also { d.readFully(it) }.toString(Charsets.US_ASCII)
            require(ByteArray(4).also { d.readFully(it) }.toString(Charsets.US_ASCII) == "PUDO" && d.readInt() == 3) { "Modelo de Pudo desconocido" }
            val n = d.readInt(); val buckets = d.readInt(); val letters = d.readFloat()
            val fixes = (0 until d.readInt()).associate { text() to text() }
            val exact = HashMap<String, MutableList<String>>(); repeat(d.readInt()) { val w = text(); exact.getOrPut(w) { mutableListOf() } += text() }
            val starts = (0 until d.readInt()).map { text() to text() }
            val topics = ArrayList<String>(); val bias = FloatArray(n); val scale = FloatArray(n); val weights = Array(n) { ByteArray(buckets) }
            for (t in 0 until n) { topics += text(); bias[t] = d.readFloat(); scale[t] = d.readFloat(); d.readFully(weights[t]) }
            PudoModel(topics, bias, scale, weights, buckets, letters, fixes, exact, starts)
        }
    }
}
