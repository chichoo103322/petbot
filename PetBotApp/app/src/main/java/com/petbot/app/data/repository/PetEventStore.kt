package com.petbot.app.data.repository

import com.petbot.app.data.model.PetHealthEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 响应式宠物健康事件仓库：
 * - 启动时加载演示样本数据
 * - 每次调用 DeepSeek 完成真实拍照/选图诊断后，自动插入列表顶部并实时刷新卡片与详情页
 */
object PetEventStore {

    private val _events = MutableStateFlow(MockPetRepository.sampleEvents)
    val events: StateFlow<List<PetHealthEvent>> = _events.asStateFlow()

    fun addEvent(event: PetHealthEvent) {
        _events.update { current -> listOf(event) + current }
    }

    fun getEventById(id: String): PetHealthEvent? {
        return _events.value.find { it.id == id }
    }
}
