package cn.tonglu.app.ui.school

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import cn.tonglu.app.data.coursebank.CampusScan
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.school.*
import cn.tonglu.app.data.community.communityResult

internal val LocalSchoolNavigation = staticCompositionLocalOf<SchoolNavigation?> { null }

internal class SchoolNavigation(
    private val preferences: SharedPreferences, private val owner: String, val login: () -> Unit = {},
) {
    var requestScan by mutableStateOf(false)
    var scan by mutableStateOf(preferences.getString("scanSchool:$owner", null)?.let {
        CampusScan(it, preferences.getLong("scanTime:$owner", 0))
    })
        private set

    fun recordScan(schoolId: String) {
        if (school?.id != schoolId) return
        val result = CampusScan(schoolId, System.currentTimeMillis())
        preferences.edit().putString("scanSchool:$owner", schoolId).putLong("scanTime:$owner", result.time).apply()
        scan = result
    }

    var assignment by mutableStateOf(SchoolAssignment())
        private set
    var assignmentReady by mutableStateOf(false)
        private set
    var assignmentError by mutableStateOf<String?>(null)
    var skipped by mutableStateOf(preferences.getBoolean("$owner:skipped", false))
        private set
    var recent by mutableStateOf(preferences.getString("$owner:recent", null)?.lines().orEmpty())
        private set
    var viewed by mutableStateOf<SchoolInfo?>(null)
        private set
    var sheetOpen by mutableStateOf(false)
    var changeOpen by mutableStateOf(false)
    var refresh by mutableIntStateOf(0)
    /** 已经确认账号没选过学校；还在查询时为 false。 */
    val needsSchool: Boolean get() = assignmentReady && assignment.school == null
    val school: SchoolInfo? get() = activeSchool(assignment.school, viewed)
    val postRestriction: String? get() = schoolPostRestriction(assignment.school?.id, viewed?.id)

    fun access(feature: SchoolFeature): SchoolFeatureAvailability =
        if (school == null && !assignmentReady) SchoolFeatureAvailability.WAITING
        else school.featureAvailability(feature)

    fun applyAssignment(value: SchoolAssignment) {
        val changedSchool = assignment.school?.id != value.school?.id
        assignment = value
        assignmentReady = true
        assignmentError = null
        if (changedSchool && value.school != null) returnHome()
    }

    fun skip() {
        skipped = true
        preferences.edit().putBoolean("$owner:skipped", true).apply()
    }

    fun visit(school: SchoolInfo) {
        sheetOpen = false
        if (school.id == assignment.school?.id) {
            returnHome()
            return
        }
        viewed = school
        recent = rememberSchoolVisit(recent, school.id)
        preferences.edit().putString("$owner:recent", recent.joinToString("\n")).apply()
    }

    fun returnHome() { viewed = null }
}

@Composable
internal fun rememberSchoolNavigation(
    viewModel: AppViewModel, session: LocalSession?, identity: CampusIdentityDto?, ready: Boolean,
): SchoolNavigation {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("tonglu_school", Context.MODE_PRIVATE) }
    val owner = session?.let { it.userId.ifBlank { it.username } } ?: "@local"
    val sessionId = session?.sessionId
    val schools = remember(prefs, owner, sessionId) { SchoolNavigation(prefs, owner, viewModel::openLogin) }
    LaunchedEffect(schools, ready, identity, schools.refresh) {
        if (!ready) return@LaunchedEffect
        if (sessionId == null) schools.applyAssignment(SchoolAssignment())
        else communityResult { viewModel.communityAuthorized(sessionId) { mySchool(it) } }
            .onSuccess {
                it.school?.let { home -> CourseBankStore(context, owner).keepSchool(home.id) }
                schools.applyAssignment(it)
            }
            .onFailure { schools.assignmentError = communityErrorMessage(it, "无法获取我的学校") }
    }
    return schools
}
