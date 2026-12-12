package com.pico.christmastreegarden.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 圣诞树成长阶段。 */
enum class GrowthStage(val label: String) {
    EMPTY("空土地"),
    SEED("种子"),
    SPROUT("小苗"),
    SAPLING("小树"),
    FULL("完整圣诞树"),
}

/** 可悬挂的挂件类型，每种触发不同音效。 */
enum class OrnamentKind(val label: String) {
    BALL("圣诞彩球"),
    GINGERBREAD("姜饼"),
    STAR("星星挂件"),
}

/** 一条贴在树枝上的虚拟便签。 */
data class GardenNote(val id: Int, val text: String)

/**
 * 作品内共享状态。3D 场景写入，2D HUD 读取。
 * 所有读写都在主线程完成。
 */
class GardenState {
    var stage by mutableStateOf(GrowthStage.EMPTY)
        internal set
    var growth by mutableStateOf(0f)
        internal set
    var waterCount by mutableStateOf(0)
        internal set
    var snowCover by mutableStateOf(0f)
        internal set
    var isNight by mutableStateOf(false)
        internal set
    var candies by mutableStateOf(0)
        internal set
    var ornaments by mutableStateOf(0)
        internal set
    var notes by mutableStateOf(listOf<GardenNote>())
        internal set
    var selectedOrnament by mutableStateOf<OrnamentKind?>(null)
        internal set
    var message by mutableStateOf("圣诞树花园：先把种子放到客厅地面上")
        internal set
    var openedNote by mutableStateOf<GardenNote?>(null)
        internal set

    fun say(text: String) {
        message = text
    }
}
