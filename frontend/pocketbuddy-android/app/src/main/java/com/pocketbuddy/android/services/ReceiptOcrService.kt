package com.pocketbuddy.android.services

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pocketbuddy.android.domain.parser.OcrTextLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * 100% On-Device Receipt OCR service powered by Unbundled Google Play Services ML Kit.
 * Adds ~0.4 MB to APK (model cached dynamically by Play Services) and never uploads images.
 */
object ReceiptOcrService {

    suspend fun extractLinesFromUri(
        context: Context,
        imageUri: Uri
    ): Result<List<OcrTextLine>> = withContext(Dispatchers.IO) {
        runCatching {
            val image = InputImage.fromFilePath(context, imageUri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                val visionText = recognizer.process(image).await()
                val extracted = mutableListOf<OcrTextLine>()
                for (block in visionText.textBlocks) {
                    for (line in block.lines) {
                        val text = line.text.trim()
                        if (text.isEmpty()) continue
                        val box = line.boundingBox
                        extracted += OcrTextLine(
                            text = text,
                            left = box?.left ?: 0,
                            top = box?.top ?: (extracted.size * 30),
                            right = box?.right ?: 100,
                            bottom = box?.bottom ?: (extracted.size * 30 + 24)
                        )
                    }
                }
                extracted
            } finally {
                recognizer.close()
            }
        }
    }
}
