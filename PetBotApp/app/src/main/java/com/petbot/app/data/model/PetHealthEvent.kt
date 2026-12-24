package com.petbot.app.data.model

enum class HealthRiskLevel(val label: String) {
    ALERT("异常预警"),
    ATTENTION("需关注"),
    NORMAL("状态良好")
}

data class AiDiagnosisReport(
    val riskLevel: HealthRiskLevel,
    val summary: String,
    val visualObservations: List<String>,
    val possibleCauses: List<String>,
    val careSuggestions: List<String>,
    val confidencePercent: Int,
    val modelName: String = "PetHealth-Vision LLM"
)

data class PetHealthEvent(
    val id: String,
    val timeLabel: String,       // 例如 "14:20"
    val dateLabel: String,       // 例如 "今天" / "昨天"
    val title: String,           // 例如 "检测到频繁抓挠耳部"
    val briefDescription: String,
    val locationTag: String,     // 例如 "客厅巡检" / "饮水区"
    val cameraFrameHint: String, // 抓拍画面简述（本地无图时展示占位视觉）
    val imageUrl: String? = null,// 接入树莓派后端后传入真实抓拍图片 URL
    val report: AiDiagnosisReport
)
