package com.pocketbuddy.android.domain

import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionDetail
import com.pocketbuddy.android.domain.model.TransactionType
import kotlin.math.ln

/**
 * Zero-dependency On-Device Multinomial Naive Bayes classifier (~150 lines, < 2ms inference).
 * Learns continuously from the user's own local Room transaction history (notes + merchants)
 * with Laplace smoothing and confidence margin gating, without ever sending data off-device.
 */
class OnDeviceNaiveBayesCategorizer private constructor(
    private val type: TransactionType,
    private val categoryDocCounts: Map<Long, Int>,
    private val categoryWordCounts: Map<Long, Map<String, Int>>,
    private val categoryTotalWords: Map<Long, Int>,
    private val vocabularySize: Int,
    private val totalDocs: Int
) {
    data class Prediction(
        val categoryId: Long,
        val confidenceMargin: Double,
        val matchedTokens: Int
    )

    fun predict(normalizedText: String): Prediction? {
        if (totalDocs < MIN_TRAINING_DOCS || categoryDocCounts.isEmpty()) return null
        val tokens = tokenize(normalizedText)
        if (tokens.isEmpty()) return null

        val vocab = vocabularySize.coerceAtLeast(1).toDouble()
        val scores = mutableListOf<Pair<Long, Double>>()
        var bestMatchedTokens = 0

        for ((catId, docCount) in categoryDocCounts) {
            val wordCounts = categoryWordCounts[catId].orEmpty()
            val totalWords = (categoryTotalWords[catId] ?: 0).toDouble()
            val denom = totalWords + vocab

            var logProb = ln(docCount.toDouble() / totalDocs.toDouble())
            var hits = 0
            for (token in tokens) {
                val count = wordCounts[token] ?: 0
                if (count > 0) hits++
                logProb += ln((count + 1.0) / denom)
            }
            if (hits > 0) {
                scores += catId to logProb
                if (hits > bestMatchedTokens) bestMatchedTokens = hits
            }
        }

        if (scores.isEmpty() || bestMatchedTokens == 0) return null
        val sorted = scores.sortedByDescending { it.second }
        val top = sorted[0]
        val second = sorted.getOrNull(1)
        val margin = if (second != null) top.second - second.second else 1.5

        // Require meaningful posterior margin over runner-up so ambiguous words fall back cleanly
        if (margin < MIN_LOG_MARGIN) return null
        return Prediction(
            categoryId = top.first,
            confidenceMargin = margin,
            matchedTokens = bestMatchedTokens
        )
    }

    companion object {
        private const val MIN_TRAINING_DOCS = 2
        private const val MIN_LOG_MARGIN = 0.28

        private val stopWords = setOf(
            "the", "and", "for", "with", "from", "this", "that", "today", "yesterday",
            "cua", "cho", "tai", "voi", "mot", "cac", "nhung", "hom", "nay", "qua",
            "tien", "chi", "thu", "mua", "tra", "thanh", "toan", "vnd", "eur", "usd", "gbp", "jpy"
        )

        fun train(
            history: List<TransactionDetail>,
            type: TransactionType
        ): OnDeviceNaiveBayesCategorizer {
            val docCounts = HashMap<Long, Int>()
            val wordCountsByCat = HashMap<Long, MutableMap<String, Int>>()
            val totalWordsByCat = HashMap<Long, Int>()
            val vocab = HashSet<String>()
            var totalDocs = 0

            for (detail in history) {
                val tx = detail.transaction
                if (tx.type != type) continue
                val catId = tx.categoryId ?: continue
                val raw = listOfNotNull(tx.merchantName, tx.note).joinToString(" ")
                val tokens = tokenize(FormatUtils.normalizeVietnamese(raw))
                if (tokens.isEmpty()) continue

                totalDocs++
                docCounts[catId] = (docCounts[catId] ?: 0) + 1
                val catWords = wordCountsByCat.getOrPut(catId) { HashMap() }
                for (t in tokens) {
                    vocab += t
                    catWords[t] = (catWords[t] ?: 0) + 1
                }
                totalWordsByCat[catId] = (totalWordsByCat[catId] ?: 0) + tokens.size
            }

            return OnDeviceNaiveBayesCategorizer(
                type = type,
                categoryDocCounts = docCounts,
                categoryWordCounts = wordCountsByCat,
                categoryTotalWords = totalWordsByCat,
                vocabularySize = vocab.size,
                totalDocs = totalDocs
            )
        }

        fun predictCategory(
            normalizedText: String,
            type: TransactionType,
            categories: List<CategoryEntity>,
            history: List<TransactionDetail>
        ): CategoryEntity? {
            if (history.size < MIN_TRAINING_DOCS) return null
            val model = train(history, type)
            val pred = model.predict(normalizedText) ?: return null
            return categories.firstOrNull { it.id == pred.categoryId && it.type == type }
        }

        internal fun tokenize(normalized: String): List<String> {
            val unigrams = normalized
                .split(Regex("""[^a-z0-9]+"""))
                .filter { tok ->
                    tok.length >= 2 && !tok.all { it.isDigit() } && tok !in stopWords
                }
            if (unigrams.size <= 1) return unigrams
            // Include bigrams so multi-word local merchants ("banh mi", "com tam", "cantin usth") score strongly
            val out = ArrayList<String>(unigrams.size * 2)
            out.addAll(unigrams)
            for (i in 0 until unigrams.lastIndex) {
                out.add("${unigrams[i]}_${unigrams[i + 1]}")
            }
            return out
        }
    }
}

/**
 * Converts natural spoken Vietnamese & English number phrases from Voice SpeechRecognizer
 * (e.g. "phở bò năm mươi lăm nghìn" -> "phở bò 55k", "một triệu rưỡi" -> "1.5tr",
 * "coffee four point five euros" -> "coffee 4.5 euros") before passing to VietnameseQuickAddParser.
 */
object SpokenAmountNormalizer {

    private val viUnits = mapOf(
        "khong" to 0, "mot" to 1, "hai" to 2, "ba" to 3, "bon" to 4, "tu" to 4,
        "nam" to 5, "lam" to 5, "sau" to 6, "bay" to 7, "tam" to 8, "chin" to 9
    )

    private val enUnits = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19
    )

    private val enTens = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    fun normalizeSpokenText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed

        // 1. Handle common Vietnamese spoken monetary phrases like "một triệu rưỡi", "hai trăm năm mươi nghìn", "năm mươi lăm nghìn"
        var result = replaceSpokenVietnameseAmounts(trimmed)

        // 2. Handle English spoken decimals like "four point five" -> "4.5" and simple spoken integers before currency
        result = replaceSpokenEnglishAmounts(result)

        return result.replace(Regex("""\s+"""), " ").trim()
    }

    private fun replaceSpokenVietnameseAmounts(input: String): String {
        val words = input.split(Regex("""\s+"""))
        val out = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val parsed = tryParseVietnameseNumberSpan(words, i)
            if (parsed != null) {
                val (formatted, nextIndex) = parsed
                out.add(formatted)
                i = nextIndex
            } else {
                out.add(words[i])
                i++
            }
        }
        return out.joinToString(" ")
    }

    private fun tryParseVietnameseNumberSpan(words: List<String>, start: Int): Pair<String, Int>? {
        var idx = start
        var total = 0
        var pending = 0
        var hasNumberToken = false

        while (idx < words.size) {
            val norm = FormatUtils.normalizeVietnamese(words[idx])
            when {
                norm == "tram" && pending > 0 -> {
                    total += pending * 100
                    pending = 0
                    idx++
                }
                norm == "muoi" -> {
                    if (pending > 0) {
                        total += pending * 10
                        pending = 0
                    } else {
                        total += 10
                    }
                    hasNumberToken = true
                    idx++
                }
                norm == "linh" || norm == "le" -> {
                    if (!hasNumberToken) break
                    idx++
                }
                norm in viUnits -> {
                    pending = viUnits[norm] ?: 0
                    hasNumberToken = true
                    idx++
                }
                norm == "nghin" || norm == "ngan" || norm == "k" -> {
                    val value = total + pending
                    if (!hasNumberToken || value <= 0) return null
                    var suffix = ""
                    if (idx + 1 < words.size && FormatUtils.normalizeVietnamese(words[idx + 1]) == "ruoi") {
                        suffix = "5"
                        idx += 2
                    } else {
                        idx++
                    }
                    val token = if (suffix.isNotEmpty()) "${value}k$suffix" else "${value}k"
                    return token to idx
                }
                norm == "trieu" || norm == "cu" -> {
                    val value = total + pending
                    if (!hasNumberToken || value <= 0) return null
                    idx++
                    if (idx < words.size) {
                        val nextNorm = FormatUtils.normalizeVietnamese(words[idx])
                        if (nextNorm == "ruoi") {
                            return "${value}.5tr" to (idx + 1)
                        }
                        val nextDigit = viUnits[nextNorm]
                        val afterNext = if (idx + 1 < words.size) FormatUtils.normalizeVietnamese(words[idx + 1]) else ""
                        if (nextDigit != null && nextDigit in 1..9 &&
                            afterNext !in setOf("tram", "muoi", "nghin", "ngan", "k")
                        ) {
                            return "${value}tr$nextDigit" to (idx + 1)
                        }
                    }
                    return "${value}tr" to idx
                }
                else -> break
            }
        }
        return null
    }

    private fun replaceSpokenEnglishAmounts(input: String): String {
        val words = input.split(Regex("""\s+"""))
        val out = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val w0 = words[i].lowercase()
            // Pattern: "<word> point <word>" -> "4.5"
            if (i + 2 < words.size && words[i + 1].equals("point", ignoreCase = true)) {
                val left = enUnits[w0] ?: enTens[w0]
                val right = enUnits[words[i + 2].lowercase()]
                if (left != null && right != null) {
                    out.add("$left.$right")
                    i += 3
                    continue
                }
            }
            // Pattern: "<tens> <unit>" or "<unit>" immediately followed by currency word
            val nextCurrency = if (i + 1 < words.size) words[i + 1].lowercase() else ""
            val nextNextCurrency = if (i + 2 < words.size) words[i + 2].lowercase() else ""
            val currencySet = setOf("euro", "euros", "eur", "dollar", "dollars", "usd", "pound", "pounds", "gbp", "yen", "jpy")

            if (w0 in enTens && i + 1 < words.size && words[i + 1].lowercase() in enUnits && nextNextCurrency in currencySet) {
                val value = (enTens[w0] ?: 0) + (enUnits[words[i + 1].lowercase()] ?: 0)
                val normCurr = normalizeSpokenCurrency(nextNextCurrency)
                out.add("$value $normCurr")
                i += 3
                continue
            }
            if ((w0 in enUnits || w0 in enTens) && nextCurrency in currencySet) {
                val value = enUnits[w0] ?: enTens[w0] ?: 0
                val normCurr = normalizeSpokenCurrency(nextCurrency)
                out.add("$value $normCurr")
                i += 2
                continue
            }
            // Also normalize plural currency words after digits: "12 dollars" -> "12 usd", "5 euros" -> "5 eur"
            if (w0 == "dollars" || w0 == "dollar") {
                out.add("usd")
                i++
                continue
            }
            if (w0 == "euros") {
                out.add("eur")
                i++
                continue
            }
            if (w0 == "pounds" || w0 == "pound") {
                out.add("gbp")
                i++
                continue
            }

            out.add(words[i])
            i++
        }
        return out.joinToString(" ")
    }

    private fun normalizeSpokenCurrency(word: String): String = when (word.lowercase()) {
        "euro", "euros", "eur" -> "eur"
        "dollar", "dollars", "usd" -> "usd"
        "pound", "pounds", "gbp" -> "gbp"
        "yen", "jpy" -> "jpy"
        else -> word
    }
}
