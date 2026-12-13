package cn.tonglu.app.data.books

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
