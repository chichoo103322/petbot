package com.petbot.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.petbot.app.BuildConfig
import com.petbot.app.data.model.AiDiagnosisReport
import com.petbot.app.data.model.HealthRiskLevel
import com.petbot.app.data.model.PetHealthEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * DeepSeek 多模态视觉诊断服务
 * 调用 DeepSeek 官方兼容 OpenAI 的 Chat Completions 接口（模型：deepseek-flash，原生支持图像输入）
 */
class DeepSeekVisionService(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val endpointUrl: HttpUrl = HttpUrl.Builder()
        .scheme("https")
        .host("api.deepseek.com")
        .addPathSegment("chat")
        .addPathSegment("completions")
        .build()

    /**
     * 从相册/文件 Uri 读取图片并调用 DeepSeek 多模态模型生成宠物健康诊断事件
     */
    suspend fun diagnoseFromUri(
        imageUri: Uri,
        extraNote: String = "",
        locationTag: String = "相册上传诊断"
    ): Result<PetHealthEvent> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = context.contentResolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: error("无法读取所选图片，请重新选择")
            diagnoseBitmapInternal(rawBitmap, extraNote, locationTag)
        }
    }

    /**
     * 从相机拍照或抓拍得到的 Bitmap 调用 DeepSeek 多模态模型生成宠物健康诊断事件
     */
    suspend fun diagnoseFromBitmap(
        bitmap: Bitmap,
        extraNote: String = "",
        locationTag: String = "实时拍照诊断"
    ): Result<PetHealthEvent> = withContext(Dispatchers.IO) {
        runCatching {
            diagnoseBitmapInternal(bitmap, extraNote, locationTag)
        }
    }

    /**
     * 从树莓派抓拍接口（如 http://<ip>:<port>/snapshot）拉取一帧 JPEG 并进行诊断
     */
    suspend fun diagnoseFromRaspberryPiSnapshot(
        host: String,
        port: Int,
        snapshotPath: String = "/snapshot",
        extraNote: String = ""
    ): Result<PetHealthEvent> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedPath = snapshotPath.trimStart('/')
            val url = HttpUrl.Builder()
                .scheme("http")
                .host(host)
                .port(port)
                .addPathSegments(normalizedPath)
                .build()

            val req = Request.Builder().url(url).get().build()
            val bytes = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("树莓派抓拍失败 (HTTP ${resp.code})")
                resp.body?.bytes() ?: error("树莓派返回空图像")
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: error("树莓派返回的图像无法解码")
            diagnoseBitmapInternal(bitmap, extraNote, "树莓派实时抓拍")
        }
    }

    private fun diagnoseBitmapInternal(
        originalBitmap: Bitmap,
        extraNote: String,
        locationTag: String
    ): PetHealthEvent {
        val apiKey = BuildConfig.DEEPSEEK_API_KEY
        if (apiKey.isBlank()) {
            error("未配置 DEEPSEEK_API_KEY，请在 local.properties 中填写密钥")
        }

        // 1. 等比缩放至最长边不超过 1024px 并压缩为 JPEG，兼顾清晰度与传输速度
        val scaledBitmap = scaleDown(originalBitmap, maxEdge = 1024)
        val jpegBytes = ByteArrayOutputStream().use { out ->
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray()
        }

        // 2. 将抓拍图缓存到应用私有目录，供健康卡片列表与详情页持久显示
        val savedImageFile = saveToCache(jpegBytes)
        val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val dataUrl = "data:image/jpeg;base64,$base64Image"

        // 3. 构造 DeepSeek 多模态 Chat Completions 请求体
        val requestJson = JSONObject().apply {
            put("model", BuildConfig.DEEPSEEK_MODEL)
            put("temperature", 0.3)
            put("response_format", JSONObject().put("type", "json_object"))
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put("content", PetHealthPrompt.SYSTEM_ROLE_PROMPT.trim())
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "content",
                                JSONArray().apply {
                                    put(
                                        JSONObject().apply {
                                            put("type", "text")
                                            put("text", PetHealthPrompt.buildUserInstruction(extraNote))
                                        }
                                    )
                                    put(
                                        JSONObject().apply {
                                            put("type", "image_url")
                                            put("image_url", JSONObject().put("url", dataUrl))
                                        }
                                    )
                                }
                            )
                        }
                    )
                }
            )
        }

        val requestBody = requestJson.toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBody)
            .build()

        val responseText = client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("DeepSeek API 调用失败 (${response.code})：${extractErrorMessage(bodyStr)}")
            }
            bodyStr
        }

        // 4. 解析模型返回的 JSON 诊断结果
        val root = JSONObject(responseText)
        val content = root.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")

        val diagnosisJson = parseJsonObject(content)

        val riskLevel = when (diagnosisJson.optString("riskLevel", "ATTENTION").uppercase(Locale.US)) {
            "NORMAL" -> HealthRiskLevel.NORMAL
            "ALERT" -> HealthRiskLevel.ALERT
            else -> HealthRiskLevel.ATTENTION
        }

        val title = diagnosisJson.optString("title").ifBlank { "AI 宠物健康视觉评估完成" }
        val brief = diagnosisJson.optString("briefDescription")
            .ifBlank { diagnosisJson.optString("summary", "点击查看详细 AI 诊断报告") }
        val summary = diagnosisJson.optString("summary").ifBlank { brief }

        val observations = jsonArrayToList(diagnosisJson.optJSONArray("visualObservations"))
            .ifEmpty { listOf("已完成当前画面整体视觉检查") }
        val causes = jsonArrayToList(diagnosisJson.optJSONArray("possibleCauses"))
            .ifEmpty { listOf("暂未发现明确异常诱因，建议结合日常状态持续观察") }
        val suggestions = jsonArrayToList(diagnosisJson.optJSONArray("careSuggestions"))
            .ifEmpty { listOf("保持规律饮食与饮水，如出现明显不适请及时咨询执业兽医") }
        val confidence = diagnosisJson.optInt("confidencePercent", 85).coerceIn(1, 99)

        val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        return PetHealthEvent(
            id = "ai_${UUID.randomUUID().toString().take(8)}",
            timeLabel = timeLabel,
            dateLabel = "刚刚",
            title = title,
            briefDescription = brief,
            locationTag = locationTag,
            cameraFrameHint = "DeepSeek 视觉分析原图 · $timeLabel",
            imageUrl = Uri.fromFile(savedImageFile).toString(),
            report = AiDiagnosisReport(
                riskLevel = riskLevel,
                summary = summary,
                visualObservations = observations,
                possibleCauses = causes,
                careSuggestions = suggestions,
                confidencePercent = confidence,
                modelName = "DeepSeek (${BuildConfig.DEEPSEEK_MODEL})"
            )
        )
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = maxOf(width, height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (width * ratio).toInt().coerceAtLeast(1),
            (height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun saveToCache(jpegBytes: ByteArray): File {
        val dir = File(context.cacheDir, "pet_snapshots").apply { mkdirs() }
        val file = File(dir, "pet_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { it.write(jpegBytes) }
        return file
    }

    private fun parseJsonObject(rawContent: String): JSONObject {
        val trimmed = rawContent.trim()
        val cleaned = if (trimmed.startsWith("```")) {
            trimmed.substringAfter("\n").substringBeforeLast("```").trim()
        } else {
            trimmed
        }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val jsonText = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        return JSONObject(jsonText)
    }

    private fun jsonArrayToList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }

    private fun extractErrorMessage(bodyStr: String): String {
        return try {
            JSONObject(bodyStr).optJSONObject("error")?.optString("message").orEmpty()
                .ifBlank { bodyStr.take(160) }
        } catch (_: Exception) {
            bodyStr.take(160)
        }
    }
}
