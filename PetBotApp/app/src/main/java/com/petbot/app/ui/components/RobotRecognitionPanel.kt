package com.petbot.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.petbot.app.ui.theme.CardSurface
import com.petbot.app.ui.theme.CoralPrimary
import com.petbot.app.ui.theme.TextPrimary
import com.petbot.app.ui.theme.TextSecondary
import java.io.IOException
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject

private sealed interface RecognitionState {
    data class Message(val text: String) : RecognitionState

    data class Photo(
        val id: String,
        val label: String,
        val details: String,
        val image: Bitmap,
        val box: android.graphics.Rect,
    ) : RecognitionState
}

private val recognitionHttpClient = OkHttpClient.Builder()
    .callTimeout(4, TimeUnit.SECONDS)
    .build()

private val recognitionTimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

@Composable
fun RobotRecognitionPanel(host: String, port: Int) {
    val endpoint = remember(host, port) {
        try {
            HttpUrl.Builder()
                .scheme("http")
                .host(host)
                .port(port)
                .addPathSegments("api/recognition/latest")
                .build()
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var state by remember(endpoint) {
        mutableStateOf<RecognitionState>(RecognitionState.Message("正在获取识别结果…"))
    }
    LaunchedEffect(lifecycle, endpoint) {
        if (endpoint == null) {
            state = RecognitionState.Message("请检查树莓派地址和端口")
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val previous = state as? RecognitionState.Photo
                state = withContext(Dispatchers.IO) {
                    try {
                        fetchRecognition(endpoint, previous)
                    } catch (_: IOException) {
                        RecognitionState.Message("暂时无法获取识别结果")
                    } catch (_: JSONException) {
                        RecognitionState.Message("无法读取识别结果")
                    }
                }
                delay(2_000)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("树莓派识别", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            when (val current = state) {
                is RecognitionState.Message -> Text(current.text, fontSize = 13.sp, color = TextSecondary)
                is RecognitionState.Photo -> {
                    Text(current.label, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(current.details, fontSize = 12.sp, color = TextSecondary)
                    RecognitionImage(current)
                }
            }
        }
    }
}

@Composable
private fun RecognitionImage(photo: RecognitionState.Photo) {
    val image = remember(photo.image) { photo.image.asImageBitmap() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(image.width.toFloat() / image.height)
            .clip(RoundedCornerShape(12.dp)),
    ) {
        Image(
            bitmap = image,
            contentDescription = "识别原图，${photo.label}",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        Canvas(Modifier.matchParentSize()) {
            val scaleX = size.width / image.width
            val scaleY = size.height / image.height
            drawRect(
                color = CoralPrimary,
                topLeft = Offset(photo.box.left * scaleX, photo.box.top * scaleY),
                size = Size(photo.box.width() * scaleX, photo.box.height() * scaleY),
                style = Stroke(2.dp.toPx()),
            )
        }
    }
}

private fun fetchRecognition(endpoint: HttpUrl, previous: RecognitionState.Photo?): RecognitionState {
    val latest = recognitionHttpClient.newCall(Request.Builder().url(endpoint).build()).execute().use { response ->
        if (response.code == 404) return RecognitionState.Message("该设备地址未提供识别接口")
        if (!response.isSuccessful) throw IOException("识别接口返回 ${response.code}")
        JSONObject(response.body?.string() ?: throw IOException("识别接口返回空响应"))
    }
    val message = when (latest.getString("status")) {
        "ready" -> null
        "unconfigured" -> "树莓派尚未接入识别模型"
        "waiting" -> "正在等待首帧识别"
        "no_target" -> "当前未识别到目标"
        "camera_unavailable" -> "树莓派摄像头暂无画面"
        "detector_error" -> "树莓派识别失败"
        else -> "当前暂无识别结果"
    }
    if (message != null) return RecognitionState.Message(message)

    val result = latest.getJSONObject("result")
    val id = result.getString("id")
    if (previous?.id == id) return previous
    val imageUrl = endpoint.newBuilder()
        .encodedPath("/api/recognition")
        .addPathSegment(id)
        .addPathSegment("image")
        .build()
    val bitmap = recognitionHttpClient.newCall(Request.Builder().url(imageUrl).build()).execute().use { response ->
        if (response.code == 404) return RecognitionState.Message("识别原图已更新，正在刷新")
        if (!response.isSuccessful) throw IOException("识别原图返回 ${response.code}")
        val bytes = response.body?.byteStream() ?: throw IOException("识别原图响应为空")
        BitmapFactory.decodeStream(bytes) ?: throw IOException("无法解码识别原图")
    }

    val box = result.getJSONObject("bbox")
    val x = box.getInt("x")
    val y = box.getInt("y")
    val confidence = result.optDouble("confidence")
    val capturedAt = result.getString("captured_at")
    val time = runCatching {
        OffsetDateTime.parse(capturedAt).atZoneSameInstant(ZoneId.systemDefault()).format(recognitionTimeFormat)
    }.getOrDefault(capturedAt)
    val details = buildList {
        if (result.optString("source") == "recognition_demo") add("模拟数据")
        add(time)
        if (confidence in 0.0..1.0) add("置信度 ${(confidence * 100).roundToInt()}%")
    }.joinToString(" · ")

    return RecognitionState.Photo(
        id = id,
        label = if (result.isNull("label")) "识别到目标" else result.getString("label"),
        details = details,
        image = bitmap,
        box = android.graphics.Rect(x, y, x + box.getInt("width"), y + box.getInt("height")),
    )
}
