package cn.tonglu.app.notify

import androidx.annotation.DrawableRes
import cn.tonglu.app.R

/** 每种实时活动自己的小图标和颜色；[deep] 用在系统通知，[light] 用在小米的黑色岛上。 */
internal class IslandLook(@param:DrawableRes val icon: Int, val light: Int, val deep: Int)

/** 没有单独设计的活动返回 null，沿用品牌图标和主题色。 */
internal val IslandScene.look: IslandLook?
    get() = when (this) {
        IslandScene.Pomodoro -> IslandLook(R.drawable.ic_island_pomodoro, 0xFFFF9A85.toInt(), 0xFFF2604C.toInt())
        IslandScene.Course -> IslandLook(R.drawable.ic_island_course, 0xFF8DBBFF.toInt(), 0xFF4C82F2.toInt())
        IslandScene.CourseImport -> IslandLook(R.drawable.ic_island_import, 0xFFBBA8FF.toInt(), 0xFF8167E8.toInt())
        IslandScene.AppUpdate -> IslandLook(R.drawable.ic_island_update, 0xFF6FE0AE.toInt(), 0xFF22AE76.toInt())
        IslandScene.Courier -> IslandLook(R.drawable.ic_island_courier, 0xFF7FD6E0.toInt(), 0xFF2E9DB0.toInt())
        IslandScene.BookTrade -> IslandLook(R.drawable.ic_island_book, 0xFFFFD08A.toInt(), 0xFFE8993A.toInt())
        IslandScene.Competition, IslandScene.Exam, IslandScene.Listening, IslandScene.Recording -> null
    }
