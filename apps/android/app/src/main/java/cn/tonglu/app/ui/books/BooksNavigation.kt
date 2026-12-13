package cn.tonglu.app.ui.books

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.schedule.ScheduleController
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import kotlinx.coroutines.launch

internal data class BooksEntry(
    val course: String? = null,
    val id: String? = null,
    val requestWanted: Boolean = false,
    val action: BooksAction? = null,
    val scanBuybackOnOpen: Boolean = false,
    val contactRequestId: String? = null,
)

internal sealed interface BooksAction {
    data object Mine : BooksAction
    data object Publish : BooksAction
    data object Buyback : BooksAction
    data class Wanted(val seed: String, val course: String?) : BooksAction
}

internal class BooksAccess(
    val repository: BooksRepository?,
    val revision: Int,
    val open: (BooksEntry) -> Unit,
)
internal val LocalBooksAccess = staticCompositionLocalOf<BooksAccess?> { null }

private sealed interface BooksRoute {
    data object Home : BooksRoute
    data class Mine(val showBuyback: Boolean = false) : BooksRoute
    data object Verify : BooksRoute
    data class Detail(val id: String) : BooksRoute
    data class Publish(val listing: BookListing? = null, val isbn: String? = null) : BooksRoute
    data class Buyback(
        val isbn: String? = null,
        val condition: BookCondition? = null,
        val scanOnOpen: Boolean = false,
    ) : BooksRoute
    data class Wanted(val seed: String, val course: String?) : BooksRoute
}

@Composable
internal fun CourseBooksLink(course: String) {
    val access = LocalBooksAccess.current ?: return
    val repo = access.repository
    val schools = LocalSchoolNavigation.current
    val viewedSchoolId = schools?.viewed?.id
    val count = if (repo == null) null else bookLoad(repo, course, access.revision, schools?.school?.id, viewedSchoolId) {
        repo.countForCourse(course, viewedSchoolId)
    }
    val origin = rememberLaunchSource("course-books-$course", 12.dp, AppColors.SurfaceOpaque)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).launchOrigin(origin).clickable {
            origin.launch { access.open(BooksEntry(course = course, requestWanted = count?.value == 0)) }
        },
        verticalArrangement = Arrangement.Center,
    ) {
        Text("这门课的二手书", fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
        Text(
            when {
                repo == null -> "登录后查看"
                count?.error != null -> "数量加载失败，查看书单"
                count?.value == null -> "正在查询在售数量…"
                count.value == 0 -> "暂无，去求购"
                else -> "${count.value} 本在售"
            },
            color = if (count?.error != null) AppColors.Danger else AppColors.Accent,
        )
    }
}

@Composable
internal fun BooksHost(
    entry: BooksEntry,
    access: BooksAccess,
    state: AppUiState,
    campusIdentity: CampusIdentityDto?,
    schedule: ScheduleController,
    onClose: () -> Unit,
    onLogin: () -> Unit,
    onChanged: () -> Unit,
    verification: @Composable (onClose: () -> Unit) -> Unit,
) {
    val repository = access.repository
    val schools = LocalSchoolNavigation.current
    val needsSchool = schools?.assignmentReady == true && schools.assignment.school == null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layers = remember { mutableStateListOf<BooksRoute>() }
    var rootRoute by remember(entry) {
        mutableStateOf<BooksRoute?>(when (entry.action) {
            null -> entry.id?.let { BooksRoute.Detail(it) } ?: BooksRoute.Home
            BooksAction.Mine -> BooksRoute.Mine()
            BooksAction.Buyback -> BooksRoute.Buyback(scanOnOpen = entry.scanBuybackOnOpen)
            else -> null
        })
    }
    val sessionUserId = state.session?.userId.orEmpty()
    var userAttempt by remember { mutableIntStateOf(0) }
    val user = if (repository != null && sessionUserId.isEmpty()) bookLoad(repository, userAttempt) {
        repository.call { profile(it).id }
    } else BookLoad(value = sessionUserId)
    val userId = user.value
    var checkingIdentity by remember { mutableStateOf(false) }
    val onCampus = {
        Toast.makeText(context, BOOK_CAMPUS_REQUIRED, Toast.LENGTH_SHORT).show()
        if (layers.lastOrNull() != BooksRoute.Verify) layers.add(BooksRoute.Verify)
        Unit
    }
    val verify: (() -> Unit, () -> Unit, (String) -> Unit) -> Unit = { action, onUnverified, onError ->
        when {
            repository == null -> onLogin()
            campusIdentity != null -> if (campusIdentity.studentVerified || campusIdentity.emailAssociated) action() else onUnverified()
            !checkingIdentity -> {
                checkingIdentity = true
                scope.launch {
                    try {
                        bookResult { repository.call { campusIdentity(it) } }.onSuccess {
                            if (it.studentVerified || it.emailAssociated) action() else onUnverified()
                        }.onFailure {
                            onError(it.toBookError().message)
                        }
                    } finally {
                        checkingIdentity = false
                    }
                }
            }
            else -> Unit
        }
    }
    val verifiedAction: (() -> Unit) -> Unit = { action ->
        verify(action, onCampus) { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    val openPublish: (BooksRoute.Publish) -> Unit = { route ->
        if (repository != null && needsSchool) layers.add(route)
        else verifiedAction { layers.add(route) }
    }
    var actionAttempt by remember(entry) { mutableIntStateOf(0) }
    var actionError by remember(entry) { mutableStateOf<String?>(null) }
    LaunchedEffect(entry, actionAttempt) {
        val route = when (val action = entry.action) {
            BooksAction.Publish -> BooksRoute.Publish()
            is BooksAction.Wanted -> BooksRoute.Wanted(action.seed, action.course)
            else -> return@LaunchedEffect
        }
        actionError = null
        if (route is BooksRoute.Publish && repository != null && needsSchool) {
            rootRoute = route
            return@LaunchedEffect
        }
        verify({ rootRoute = route }, {
            Toast.makeText(context, BOOK_CAMPUS_REQUIRED, Toast.LENGTH_SHORT).show()
            rootRoute = BooksRoute.Verify
        }, { actionError = it })
    }
    var autoWanted by remember(entry) { mutableStateOf(entry.requestWanted) }
    LaunchedEffect(repository, userId) {
        if (autoWanted && repository != null && userId != null) {
            autoWanted = false
            verifiedAction { layers.add(BooksRoute.Wanted(seed = "", course = entry.course)) }
        }
    }

    val render: @Composable (BooksRoute, () -> Unit) -> Unit = { route, back ->
        if (route == BooksRoute.Home || repository == null) {
            BooksHome(
                repository, entry.course, access.revision, back, onLogin,
                onPublish = { openPublish(BooksRoute.Publish()) },
                onMine = { layers.add(BooksRoute.Mine()) },
                onDetail = { layers.add(BooksRoute.Detail(it)) },
                onWanted = { seed, course -> verifiedAction { layers.add(BooksRoute.Wanted(seed, course)) } },
                onBuyback = { if (repository == null) onLogin() else layers.add(BooksRoute.Buyback()) },
                onScan = { if (repository == null) onLogin() else layers.add(BooksRoute.Buyback(scanOnOpen = true)) },
            )
        } else when (route) {
            BooksRoute.Home -> Unit
            BooksRoute.Verify -> verification(back)
            is BooksRoute.Mine -> BooksMine(
                repository, access.revision, back, onDetail = { layers.add(BooksRoute.Detail(it)) },
                onWanted = { verifiedAction { layers.add(BooksRoute.Wanted("", entry.course)) } }, onChanged = onChanged,
                onPublish = { openPublish(BooksRoute.Publish()) },
                showBuyback = route.showBuyback,
            )
            is BooksRoute.Detail -> {
                if (userId == null) {
                    BooksPage("书籍详情", back) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.CenterStart) {
                            if (user.error != null) BookErrorText(user.error.message) { userAttempt++ } else BookLoading()
                        }
                    }
                } else {
                    val contactPrefs = remember(userId, context) {
                        context.getSharedPreferences("books_contact", Context.MODE_PRIVATE)
                    }
                    BookDetail(
                        repository, route.id, userId, access.revision, verifiedAction, onCampus, back,
                        onEdit = { layers.add(BooksRoute.Publish(it)) }, onChanged = onChanged,
                        contact = { contactPrefs.getString(userId, "").orEmpty() },
                        rememberContact = { contactPrefs.edit().putString(userId, it).apply() },
                        contactRequestId = entry.contactRequestId.takeIf { route.id == entry.id },
                    )
                }
            }
            is BooksRoute.Publish -> {
                val scheduleState by schedule.state.collectAsStateWithLifecycle()
                BookPublish(
                    repository, scheduleState.courses.map { it.name }.distinct(), entry.course, back, onCampus,
                    onSaved = {
                        onChanged()
                        val id = it
                        if (id != null) {
                            if (layers.isEmpty()) rootRoute = BooksRoute.Detail(id)
                            else layers[layers.lastIndex] = BooksRoute.Detail(id)
                        } else {
                            back()
                        }
                    },
                    onConflict = onChanged, editing = route.listing, initialIsbn = route.isbn,
                    onBuyback = { isbn, condition -> layers.add(BooksRoute.Buyback(isbn, condition)) },
                )
            }
            is BooksRoute.Buyback -> BookBuyback(
                repository, route.isbn, route.condition, verifiedAction, onCampus, back,
                onPublish = { isbn ->
                    if (isbn == route.isbn && route.condition != null) {
                        back()
                    } else {
                        openPublish(BooksRoute.Publish(isbn = isbn))
                    }
                },
                onBooked = {
                    onChanged()
                    Toast.makeText(context, "预约成功", Toast.LENGTH_SHORT).show()
                    if (layers.isEmpty()) rootRoute = BooksRoute.Mine(showBuyback = true)
                    else layers[layers.lastIndex] = BooksRoute.Mine(showBuyback = true)
                },
                scanOnOpen = route.scanOnOpen,
            )
            is BooksRoute.Wanted -> BookWantedForm(repository, route.seed, route.course, back, onCampus) {
                onChanged()
                Toast.makeText(context, "求购已发布", Toast.LENGTH_SHORT).show()
                back()
            }
        }
    }

    val rootOperation = remember { BookOperation() }
    OverlayLayerHost(onClose = onClose, backEnabled = !rootOperation.busy, dialog = entry.course != null) { closeRoot ->
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalBookOperation provides rootOperation) {
                val route = rootRoute
                if (route != null) render(route, closeRoot)
                else BooksPage("二手书", closeRoot) {
                    Box(Modifier.padding(16.dp)) {
                        val error = actionError
                        if (error == null) BookLoading() else BookErrorText(error) { actionAttempt++ }
                    }
                }
            }
            layers.forEachIndexed { index, layer ->
                key(index, layer) {
                    val operation = remember { BookOperation() }
                    OverlayLayerHost(backEnabled = !operation.busy, onClose = {
                        OverlayDismissGuard.arm()
                        if (layers.lastIndex == index) layers.removeAt(index)
                    }) { close ->
                        CompositionLocalProvider(LocalBookOperation provides operation) { render(layer, close) }
                    }
                }
            }
        }
    }
}
