package com.pocketbuddy.android.services

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.pocketbuddy.android.domain.AppLanguage
import com.pocketbuddy.android.domain.FormatUtils
import com.pocketbuddy.android.domain.parser.ReceiptParseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * 100% On-Device receipt item translation powered by Google ML Kit Language ID + Translate.
 * Downloads a compact (~30 MB) language pack once on first use for each foreign language,
 * then translates foreign supermarket items (Italian, French, German, Spanish, etc.) offline for free.
 */
object ReceiptTranslationHelper {

    suspend fun translateReceiptOffline(
        result: ReceiptParseResult,
        targetAppLanguage: AppLanguage
    ): Result<ReceiptParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (result.items.isEmpty()) {
                return@runCatching result
            }

            val sampleText = buildString {
                result.merchantName?.let { append(it).append('\n') }
                result.items.take(10).forEach { item ->
                    append(item.originalName ?: item.name).append('\n')
                }
            }.trim()

            val detectedTag = detectSourceLanguageTag(sampleText, result.detectedLanguage)
            val sourceMlKitLang = detectedTag?.let { TranslateLanguage.fromLanguageTag(it) }
                ?: inferFallbackLanguage(sampleText, targetAppLanguage)
            val targetMlKitLang = when (targetAppLanguage) {
                AppLanguage.VI -> TranslateLanguage.VIETNAMESE
                AppLanguage.EN -> TranslateLanguage.ENGLISH
            }

            if (sourceMlKitLang == null || sourceMlKitLang == targetMlKitLang) {
                return@runCatching result.copy(detectedLanguage = sourceMlKitLang ?: detectedTag)
            }

            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceMlKitLang)
                .setTargetLanguage(targetMlKitLang)
                .build()
            val translator = Translation.getClient(options)
            try {
                // Allow download over Wi-Fi or mobile data so first-time translation works anywhere
                val conditions = DownloadConditions.Builder().build()
                translator.downloadModelIfNeeded(conditions).await()

                val translatedItems = result.items.map { item ->
                    val sourceName = item.originalName ?: item.name
                    val translated = runCatching { translator.translate(sourceName).await().trim() }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: sourceName
                    if (translated.equals(sourceName, ignoreCase = true)) {
                        item
                    } else {
                        item.copy(
                            name = translated,
                            originalName = sourceName
                        )
                    }
                }
                result.copy(
                    items = translatedItems,
                    detectedLanguage = sourceMlKitLang
                )
            } finally {
                translator.close()
            }
        }
    }

    private suspend fun detectSourceLanguageTag(
        sampleText: String,
        existingTag: String?
    ): String? {
        if (!existingTag.isNullOrBlank() && TranslateLanguage.fromLanguageTag(existingTag) != null) {
            return existingTag
        }
        val identifier = LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.35f)
                .build()
        )
        return try {
            val code = identifier.identifyLanguage(sampleText).await()
            if (code == "und" || code.isBlank()) null else code
        } finally {
            identifier.close()
        }
    }

    internal fun inferFallbackLanguage(sampleText: String, targetAppLanguage: AppLanguage): String? {
        val norm = FormatUtils.normalizeVietnamese(sampleText)
        return when {
            listOf("esselunga", "conad", "acqua", "prosciutto", "olio", "formaggio", "latte", "pane", "rigatoni", "milano", "roma")
                .any { norm.contains(it) } -> TranslateLanguage.ITALIAN
            listOf("carrefour", "monoprix", "auchan", "baguette", "lait", "fromage", "poulet", "avocats", "paris", "boulangerie")
                .any { norm.contains(it) } -> TranslateLanguage.FRENCH
            listOf("rewe", "edeka", "aldi", "lidl", "milch", "brot", "wasser", "kase", "fleisch", "berlin", "munchen")
                .any { norm.contains(it) } -> TranslateLanguage.GERMAN
            listOf("mercadona", "agua", "leche", "queso", "pollo", "jamon", "madrid", "barcelona")
                .any { norm.contains(it) } -> TranslateLanguage.SPANISH
            targetAppLanguage == AppLanguage.VI -> TranslateLanguage.ENGLISH
            else -> null
        }
    }
}
