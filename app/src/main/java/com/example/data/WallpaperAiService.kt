package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val TAG = "WallpaperAiService"
private const val PRIMARY_PLANNER_TIMEOUT_MS = 25_000L
private const val FALLBACK_PLANNER_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class PlannedWallpaperConcept(
    val title: String,
    val prompt: String,
    val tags: List<String>,
)

data class GeneratedWallpaperFile(
    val wallpaperId: String,
    val title: String,
    val prompt: String,
    val tags: List<String>,
    val fileName: String,
    val category: WallpaperCategory,
    val resolution: ResolutionTier,
    val dateKey: String,
)

class WallpaperAiService(private val context: Context) {

    private val conceptSchema = Schema.obj(
        properties = mapOf(
            "concepts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short poetic wallpaper title (2-4 words)"),
                        "prompt" to Schema.string(description = "Detailed visual prompt for a vertical 9:16 4K smartphone wallpaper without any text or watermark"),
                        "tags" to Schema.array(
                            items = Schema.string(),
                            description = "3 to 5 lowercase search tags"
                        ),
                    )
                ),
                description = "Exactly 5 distinct wallpaper concepts for today's daily drop"
            )
        )
    )

    private fun plannerConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = conceptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlannerModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = plannerConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackPlannerModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = plannerConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun imageModelFor(resolution: ResolutionTier): GenerativeModel {
        val targetSize = if (resolution == ResolutionTier.UHD_4K) {
            ImageSize.SIZE_2K
        } else {
            ImageSize.SIZE_1K
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.PORTRAIT_9x16)
                    .setImageSize(targetSize)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runPlannerWithFailover(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_PLANNER_TIMEOUT_MS) { block(primaryPlannerModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary planner timed out; switching to fallback model", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary planner hit transient error; switching to fallback model", e)
        }
        return withTimeout(FALLBACK_PLANNER_TIMEOUT_MS) { block(fallbackPlannerModel) }
    }

    suspend fun planDailyConcepts(
        category: WallpaperCategory,
        dateKey: String,
        count: Int,
    ): List<PlannedWallpaperConcept> {
        val targetCount = count.coerceIn(1, 5)
        val instruction = """
            Create exactly $targetCount completely distinct, museum-grade vertical smartphone wallpaper concepts for the category "${category.label}" for date $dateKey.
            Style focus: ${category.artDirectionHint}.
            Every prompt must describe composition, lighting, color palette, mood, and ultra-crisp 4K detail with clean negative space in the upper third for a lock screen clock. Never include text, letters, logos, or watermarks.
        """.trimIndent()

        val jsonText = runPlannerWithFailover { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Planner returned an empty response.")
        }

        val root = JSONObject(jsonText)
        val array = root.getJSONArray("concepts")
        val concepts = mutableListOf<PlannedWallpaperConcept>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val title = obj.optString("title", "${category.label} Edition ${i + 1}").trim()
            val prompt = obj.optString("prompt", "").trim()
            val tagsArray = obj.optJSONArray("tags")
            val tags = mutableListOf<String>()
            if (tagsArray != null) {
                for (j in 0 until tagsArray.length()) {
                    val t = tagsArray.optString(j, "").trim().lowercase()
                    if (t.isNotBlank()) tags.add(t)
                }
            }
            if (prompt.isNotBlank()) {
                concepts.add(
                    PlannedWallpaperConcept(
                        title = title.take(100),
                        prompt = prompt.take(500),
                        tags = (tags + category.id.lowercase()).distinct().take(8),
                    )
                )
            }
        }
        if (concepts.isEmpty()) {
            throw IllegalStateException("No wallpaper concepts were generated.")
        }
        return concepts.take(targetCount)
    }

    suspend fun generateSingleWallpaper(
        concept: PlannedWallpaperConcept,
        category: WallpaperCategory,
        resolution: ResolutionTier,
        dateKey: String,
        slotIndex: Int,
    ): GeneratedWallpaperFile {
        val model = imageModelFor(resolution)
        val fullPrompt = "${concept.prompt}. Vertical 9:16 smartphone wallpaper, ultra-detailed ${resolution.label}, no text, no watermark."

        val bitmap: Bitmap = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            val response = model.generateContent(fullPrompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Image model returned no image bytes.")
        }

        val wallpaperId = "gen_${category.id.lowercase()}_${dateKey.replace("-", "")}_${slotIndex}_${System.currentTimeMillis() % 100000}"
        val fileName = "$wallpaperId.jpg"

        withContext(Dispatchers.IO) {
            val dir = wallpapersDir(context)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { stream ->
                val saved = bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
                if (!saved) {
                    throw IllegalStateException("Failed to write generated wallpaper to storage.")
                }
            }
        }

        return GeneratedWallpaperFile(
            wallpaperId = wallpaperId,
            title = concept.title,
            prompt = concept.prompt,
            tags = concept.tags,
            fileName = fileName,
            category = category,
            resolution = resolution,
            dateKey = dateKey,
        )
    }

    companion object {
        fun wallpapersDir(context: Context): File =
            File(context.applicationContext.filesDir, "daily_wallpapers")

        fun fileForName(context: Context, fileName: String): File =
            File(wallpapersDir(context), fileName)
    }
}
