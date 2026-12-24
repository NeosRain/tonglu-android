package cn.tonglu.app.data.books

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** 后端约定的时间格式；不用 java.time，安卓 8 以下没有。 */
internal fun courierUtc() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}

data class CourierOrder(
    val id: String,
    val pickup: String,
    val destination: String,
    val parcel: String,
    val dueAt: String,
    val feeCents: Int,
    val status: String,
    val mine: Boolean,
    val codeSuffix: String?,
)

data class CreateCourierOrder(
    val pickup: String,
    val destination: String,
    val parcel: String,
    val dueAt: String,
    val feeCents: Int,
    val codeSuffix: String,
)

data class CourierChange(val action: String)
