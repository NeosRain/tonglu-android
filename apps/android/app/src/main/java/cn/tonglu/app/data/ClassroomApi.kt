package cn.tonglu.app.data

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

internal interface ClassroomApi {
    @GET("classrooms/meta")
    suspend fun meta(): ClassroomMeta

    @GET("classrooms/free")
    suspend fun free(
        @Query("date") date: String,
        @Query("from") from: Int?,
        @Query("to") to: Int?,
        @Query("building") building: String?,
        @Query("includeLabs") includeLabs: Boolean,
    ): ClassroomResults

    @GET("classrooms/rooms/{id}/week")
    suspend fun roomWeek(@Path("id") id: String, @Query("week") week: Int): ClassroomWeek
}

internal data class ClassroomMeta(
    val code: String?,
    val bigPeriods: List<ClassroomBigPeriod>?,
    val buildings: List<ClassroomBuilding>?,
    val currentWeek: Int? = null,
)

internal data class ClassroomBigPeriod(val no: Int?, val start: String?, val end: String?)
internal data class ClassroomBuilding(val code: String?, val name: String?)

internal data class ClassroomResults(
    val termCode: String?,
    val week: Int?,
    val weekday: Int?,
    val from: Int?,
    val to: Int?,
    val outOfTerm: Boolean?,
    val dayOver: Boolean?,
    val buildings: List<ClassroomBuildingResults>?,
)

internal data class ClassroomBuildingResults(val code: String?, val name: String?, val rooms: List<ClassroomRoom>?)

internal data class ClassroomRoom(
    val id: String?,
    val room: String?,
    val floor: Int?,
    val kind: String?,
    val roomType: String?,
    val tags: List<String>?,
    val note: String?,
    val status: String?,
    val freeUntil: Int?,
    val warn: String?,
)

internal data class ClassroomWeek(val slots: List<ClassroomWeekSlot>?)

internal data class ClassroomWeekSlot(
    val weekday: Int?,
    val startPeriod: Int?,
    val endPeriod: Int?,
    val course: String?,
    val uncertain: Boolean?,
)
