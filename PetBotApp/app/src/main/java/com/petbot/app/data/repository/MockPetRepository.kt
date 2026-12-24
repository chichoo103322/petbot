package com.petbot.app.data.repository

import com.petbot.app.data.model.AiDiagnosisReport
import com.petbot.app.data.model.HealthRiskLevel
import com.petbot.app.data.model.PetHealthEvent

/**
 * 演示数据仓库：用于第一阶段 UI 预览与交互测试（完全离线可用）。
 * 后续可直接替换为树莓派后端 HTTP 接口或本地 Room 数据库。
 */
object MockPetRepository {

    val sampleEvents: List<PetHealthEvent> = listOf(
        PetHealthEvent(
            id = "evt_001",
            timeLabel = "14:20",
            dateLabel = "今天",
            title = "检测到频繁抓挠耳部（已持续 6 次）",
            briefDescription = "过去 30 分钟内多次甩头并抓挠右耳，AI 建议检查耳道是否有红肿或异物。",
            locationTag = "客厅沙发旁",
            cameraFrameHint = "抓拍帧 #1420 · 客厅视角（右耳抓挠特写）",
            imageUrl = null,
            report = AiDiagnosisReport(
                riskLevel = HealthRiskLevel.ALERT,
                summary = "视觉识别到宠物在短时间内高频抓挠右耳并伴随甩头动作，存在耳部不适或轻度耳道感染风险。",
                visualObservations = listOf(
                    "14:05–14:20 共捕获 6 次后爪抓挠右耳动作，单次持续 3~5 秒",
                    "头部轻微向右倾斜，耳廓外缘可见轻度泛红",
                    "整体步态平稳，精神状态尚可，未见明显流涕或眼部分泌物"
                ),
                possibleCauses = listOf(
                    "耳螨、细菌或真菌性外耳炎早期表现",
                    "耳道潮湿（如近期洗澡未完全吹干）引起的瘙痒",
                    "接触灰尘或花粉导致的局部过敏反应"
                ),
                careSuggestions = listOf(
                    "回到家后先轻柔翻开右耳检查是否有深褐色分泌物或异味",
                    "可使用宠物专用温和洗耳液进行基础清洁，保持耳道干燥",
                    "若 24 小时内抓挠频率未下降或出现红肿破皮，建议及时前往宠物医院做耳道镜检"
                ),
                confidencePercent = 91
            )
        ),
        PetHealthEvent(
            id = "evt_002",
            timeLabel = "11:45",
            dateLabel = "今天",
            title = "今日饮水量偏少（约 120ml）",
            briefDescription = "较近 7 日同期平均饮水量下降约 35%，进食区停留时间偏短。",
            locationTag = "餐厅饮水区",
            cameraFrameHint = "抓拍帧 #1145 · 饮水区（低头舔水记录）",
            imageUrl = null,
            report = AiDiagnosisReport(
                riskLevel = HealthRiskLevel.ATTENTION,
                summary = "上午时段宠物仅靠近水碗 2 次，估算饮水量低于日常基线，建议关注排尿与补水情况。",
                visualObservations = listOf(
                    "08:30–11:45 共检测到 2 次饮水行为，单次舔水时长约 8 秒",
                    "水碗水位与清晨相比下降幅度较小",
                    "宠物在客厅午休时间较昨日增加约 25 分钟"
                ),
                possibleCauses = listOf(
                    "室内温度较低或近期运动量减少导致口渴感降低",
                    "饮水机滤芯久未更换或水碗水质不新鲜",
                    "需留意是否伴随食欲下降或口腔不适"
                ),
                careSuggestions = listOf(
                    "更换新鲜凉白开并清洗水碗，必要时可加入少量宠物专用冻干汤包诱导饮水",
                    "晚间观察排尿颜色是否偏黄、排尿次数是否正常",
                    "若连续 2 天饮水量显著偏低且精神萎靡，建议咨询兽医"
                ),
                confidencePercent = 86
            )
        ),
        PetHealthEvent(
            id = "evt_003",
            timeLabel = "08:30",
            dateLabel = "今天",
            title = "晨间进食正常，活动状态良好",
            briefDescription = "已完成早餐进食并在客厅与阳台正常巡游，体态与精神表现均正常。",
            locationTag = "阳台活动区",
            cameraFrameHint = "抓拍帧 #0830 · 阳台视角（晨间巡检正常）",
            imageUrl = null,
            report = AiDiagnosisReport(
                riskLevel = HealthRiskLevel.NORMAL,
                summary = "晨间视觉巡检未发现异常症状，宠物食欲正常、眼神明亮、行动敏捷。",
                visualObservations = listOf(
                    "08:12 开始进食，约 4 分钟内吃完约 90% 狗粮",
                    "毛发顺滑无明显局部脱毛，站立与小跑姿态对称",
                    "对机器人呼唤有积极抬头互动反应"
                ),
                possibleCauses = listOf(
                    "当前处于健康稳定状态，无明显异常诱因"
                ),
                careSuggestions = listOf(
                    "保持当前饮食节律与每日 30 分钟以上互动活动量",
                    "可继续开启机器人定时巡检，记录全天行为基线"
                ),
                confidencePercent = 96
            )
        ),
        PetHealthEvent(
            id = "evt_004",
            timeLabel = "21:10",
            dateLabel = "昨天",
            title = "疑似短暂干呕动作（1 次）",
            briefDescription = "进食零食后出现约 6 秒低头伸颈干呕动作，随后恢复正常饮水。",
            locationTag = "客厅地毯区",
            cameraFrameHint = "抓拍帧 #2110 · 客厅地毯（行为异常抓拍）",
            imageUrl = null,
            report = AiDiagnosisReport(
                riskLevel = HealthRiskLevel.ATTENTION,
                summary = "捕获到 1 次短暂干呕姿态，未见呕吐物排出，后续 20 分钟观察行为恢复正常。",
                visualObservations = listOf(
                    "21:09 宠物低头伸颈、腹部轻微抽动，持续约 6 秒",
                    "地面图像分割未检测到明显呕吐物或泡沫",
                    "21:12 自主前往饮水区喝水，随后安静趴卧休息"
                ),
                possibleCauses = listOf(
                    "进食过快或零食颗粒略大引起短暂咽部刺激",
                    "轻度毛球或胃部轻微反酸",
                    "如后续反复出现，需排查呼吸道感染或肠胃炎"
                ),
                careSuggestions = listOf(
                    "改用慢食碗或将零食掰小后喂食，避免狼吞虎咽",
                    "重点关注未来 12 小时内是否再次出现干呕、咳嗽或腹泻",
                    "若出现连续呕吐、吐白沫或拒食，应尽快就医"
                ),
                confidencePercent = 84
            )
        )
    )

    fun getEventById(id: String): PetHealthEvent? = sampleEvents.find { it.id == id }
}
