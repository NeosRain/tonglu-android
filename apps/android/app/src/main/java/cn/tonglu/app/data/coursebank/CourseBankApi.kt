package cn.tonglu.app.data.coursebank

import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query

data class CourseCount(val courseName: String, val count: Int)
data class CourseBankInfo(
    val id: String, val courseName: String, val title: String, val description: String?,
    val version: Int, val count: Int, val typeCounts: Map<String, Int>, val sha256: String,
    val starCount: Int, val downloadCount: Int, val authorName: String?, val mine: Boolean, val starred: Boolean,
    /** 服务端发布前审核：REVIEWING 时只有作者自己看得到。旧服务端不返回，为 null。 */
    val status: String? = null,
)
data class BankUpload(
    val courseName: String, val title: String, val description: String, val copyrightAgreed: Boolean,
    val bank: CourseBank,
)
data class BankReport(val reason: String, val details: String? = null)
data class BankStar(val starred: Boolean, val starCount: Int)

interface CourseBankApi {
    @GET("question-banks/course/courses")
    suspend fun bankCourses(@Header("Authorization") bearer: String?, @Query("q") q: String,
        @Query("schoolId") schoolId: String? = null): List<CourseCount>

    @GET("question-banks/course")
    suspend fun courseBanks(@Header("Authorization") bearer: String?, @Query("course") course: String,
        @Query("schoolId") schoolId: String? = null): List<CourseBankInfo>

    @GET("question-banks/course/{id}/download")
    suspend fun downloadCourseBank(@Header("Authorization") bearer: String?, @Path("id") id: String,
        @Query("schoolId") schoolId: String? = null): ResponseBody

    @POST("question-banks/course")
    suspend fun publishCourseBank(@Header("Authorization") bearer: String, @Body upload: BankUpload)

    @PUT("question-banks/course/{id}")
    suspend fun updateCourseBank(@Header("Authorization") bearer: String, @Path("id") id: String, @Body upload: BankUpload)

    @DELETE("question-banks/course/{id}")
    suspend fun deleteCourseBank(@Header("Authorization") bearer: String, @Path("id") id: String)

    @POST("question-banks/course/{id}/star")
    suspend fun starBank(@Header("Authorization") bearer: String, @Path("id") id: String): BankStar

    @DELETE("question-banks/course/{id}/star")
    suspend fun unstarBank(@Header("Authorization") bearer: String, @Path("id") id: String): BankStar

    @POST("question-banks/course/{id}/report")
    suspend fun reportBank(@Header("Authorization") bearer: String, @Path("id") id: String, @Body report: BankReport)
}
