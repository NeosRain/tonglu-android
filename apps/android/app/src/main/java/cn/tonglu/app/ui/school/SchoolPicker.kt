package cn.tonglu.app.ui.school

import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.school.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.noticeBackground
import cn.tonglu.app.ui.noticeForeground
import kotlinx.coroutines.launch

@Composable
internal fun SchoolLabel(enabled: Boolean = true) {
    val nav = LocalSchoolNavigation.current ?: return
    TextButton(onClick = { nav.sheetOpen = true }, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.widthIn(max = 128.dp)) {
        Text(nav.school?.name ?: "选择学校", Modifier.weight(1f, fill = false), color = AppColors.TextPrimary,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(" ▾", color = AppColors.TextPrimary)
    }
}

@Composable
internal fun SchoolVisitorBanner(modifier: Modifier = Modifier) {
    val nav = LocalSchoolNavigation.current ?: return
    // 没登录或没绑定学校的人没有「本校」，选了学校不算逛别校（#120）。
    if (nav.postRestriction == null || nav.assignment.school == null) return
    val ink = noticeForeground(Color(0xFF864500))
    Row(modifier.fillMaxWidth().background(noticeBackground(Color(0xFFFFF0DC)), RoundedCornerShape(12.dp))
        .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("正在逛别的学校 · 可看可评论", Modifier.weight(1f), color = ink, fontSize = 13.sp)
        TextButton(onClick = nav::returnHome, contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.widthIn(max = 154.dp)) {
            Text(nav.assignment.school?.let { "回 ${it.name}" } ?: "回辽宁", color = ink, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun CommunityScopeTabs(
    value: CommunityScope, schoolSelected: Boolean, onSelect: (CommunityScope) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CommunityScope.entries.forEach { range ->
            val allowed = enabled && (schoolSelected || range == CommunityScope.PROVINCE)
            SchoolChip(range.label, selected = value == range, enabled = allowed) { onSelect(range) }
        }
    }
}

@Composable
internal fun SchoolOverlays(viewModel: AppViewModel, sessionId: String?, dialog: Boolean = false, onVerification: () -> Unit) {
    val nav = LocalSchoolNavigation.current ?: return
    val initial = nav.assignmentReady && nav.assignment.school == null && !nav.skipped
    if (nav.sheetOpen) SchoolSwitchSheet(viewModel, nav)
    if (!initial && !nav.changeOpen) return

    val scope = rememberCoroutineScope()
    val assignment = nav.assignment
    val locked = sessionId != null && assignment.schoolLockedAt != null
    var campusSchool by remember { mutableStateOf<SchoolInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var changing by remember { mutableStateOf<Pair<SchoolInfo, SchoolCampus?>?>(null) }
    fun close() {
        OverlayDismissGuard.arm()
        if (initial) nav.skip()
        nav.changeOpen = false
    }
    fun save(school: SchoolInfo, campus: SchoolCampus?) {
        if (sessionId == null) {
            nav.visit(school)
            close()
            return
        }
        busy = true
        error = null
        scope.launch {
            communityResult {
                viewModel.communityAuthorized(sessionId) { setMySchool(it, SetSchoolRequest(school.id, campus?.id)) }
            }.onSuccess { nav.applyAssignment(it); nav.returnHome(); nav.refresh++; close() }
                .onFailure { error = communityErrorMessage(it, "学校没有保存，请重试") }
            busy = false
        }
    }
    fun choose(school: SchoolInfo, campus: SchoolCampus?) {
        val home = assignment.school
        if (sessionId != null && home != null && home.id != school.id) changing = school to campus else save(school, campus)
    }
    OverlayLayerHost(onClose = ::close, backEnabled = !busy, dialog = dialog) { requestClose ->
        BackHandler(enabled = campusSchool != null) { if (!busy) campusSchool = null }
        Column(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding().imePadding()) {
            GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
                BackButton(onClick = { if (!busy) { if (campusSchool != null) campusSchool = null else requestClose() } })
                cn.tonglu.app.ui.components.SettingsTitle(if (campusSchool != null) "选择校区" else if (initial) "" else "更换学校")
            }
            if (initial && campusSchool == null) Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("你在哪所学校？", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineSmall)
                Text("选好后，空教室、社区和题库都会换成你们学校的", color = AppColors.TextSecondary)
            }
            error?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = AppColors.Danger) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
            val school = campusSchool
            when {
                school != null -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
                    item { Text(school.name, color = AppColors.TextSecondary, modifier = Modifier.padding(bottom = 8.dp)) }
                    items(school.campuses, key = SchoolCampus::id) { campus ->
                        SchoolRow(school.name, campus.name, enabled = !busy) { choose(school, campus) }
                    }
                }
                locked -> Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    assignment.school?.let { home ->
                        SchoolRow(home.name, assignment.schoolSummary, enabled = home.needsCampusChoice) { campusSchool = home }
                        if (home.needsCampusChoice) TextButton(onClick = { campusSchool = home }) { Text("更改校区") }
                    }
                    Text("更换学校需重新学信网认证", color = AppColors.TextSecondary)
                    TextButton(onClick = { close(); onVerification() }) { Text("去学信网认证") }
                }
                else -> SchoolDirectoryPage(viewModel, assignment, Modifier.weight(1f), enabled = !busy) { entry ->
                    if (entry.needsCampusChoice) campusSchool = entry else choose(entry, entry.campuses.singleOrNull())
                }
            }
            if (initial && campusSchool == null) TextButton(onClick = requestClose, enabled = !busy,
                modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("先随便看看") }
        }
        changing?.let { (school, campus) ->
            OriginAlertDialog(
                onDismissRequest = { changing = null },
                title = { Text("换到${school.name}？") },
                text = { Text("每 30 天只能换一次学校。从旧学校下载的题库会从手机里移除，作答记录和你自己导入的题库会保留。") },
                confirmButton = { TextButton(onClick = { closeWith { changing = null; save(school, campus) } }) { Text("确定更换") } },
                dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
            )
        }
    }
}

private val SchoolAssignment.schoolSummary: String
    get() = listOfNotNull(campus?.name, "学信网已认证 ✓".takeIf { chsiVerified }).joinToString(" · ")

private class SchoolDirectory {
    var schools by mutableStateOf<List<SchoolInfo>?>(null)
    var error by mutableStateOf<String?>(null)
    var attempt by mutableIntStateOf(0)
}

@Composable
private fun rememberSchoolDirectory(viewModel: AppViewModel): SchoolDirectory {
    val directory = remember { SchoolDirectory() }
    LaunchedEffect(viewModel, directory.attempt) {
        directory.error = null
        communityResult { viewModel.apiOrNull().schools().flatMap(SchoolCity::schools) }
            .onSuccess { directory.schools = it }
            .onFailure { directory.error = communityErrorMessage(it, "学校名单加载失败") }
    }
    return directory
}

@Composable
private fun SchoolDirectoryPage(
    viewModel: AppViewModel, assignment: SchoolAssignment, modifier: Modifier, enabled: Boolean, onSelect: (SchoolInfo) -> Unit,
) {
    val directory = rememberSchoolDirectory(viewModel)
    var search by remember { mutableStateOf("") }
    var selectedCity by remember { mutableStateOf<String?>(null) }
    val schools = directory.schools
    val groups = remember(schools, search) { groupSchools(schools.orEmpty(), search) }
    val group = groups.firstOrNull { it.city == selectedCity } ?: groups.firstOrNull()
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(search, { search = it; selectedCity = null }, hint = "搜索学校名或简称", enabled = enabled)
        assignment.school?.takeIf { assignment.chsiVerified }?.let { home ->
            Text("我的学校", color = AppColors.TextSecondary, fontSize = 13.sp)
            SchoolRow(home.name, assignment.schoolSummary, enabled = enabled) { onSelect(home) }
        }
        if (schools == null || group == null) {
            SchoolDirectoryStatus(directory)
        } else Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(Modifier.widthIn(min = 70.dp, max = 94.dp).selectableGroup()) {
                items(groups, key = SchoolCity::city) { city ->
                    SchoolChip(city.city.ifBlank { "其他" }, city.city == group.city) { selectedCity = city.city }
                }
            }
            key(group.city) {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                    item {
                        Text("${group.city.ifBlank { "其他" }} · ${group.schools.size} 所", Modifier.padding(8.dp),
                            color = AppColors.TextSecondary, fontSize = 13.sp)
                    }
                    items(group.schools, key = SchoolInfo::id) { school ->
                        SchoolRow(school.name, school.cluster.orEmpty(), enabled = enabled) { onSelect(school) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SchoolSwitchSheet(viewModel: AppViewModel, nav: SchoolNavigation) {
    val directory = rememberSchoolDirectory(viewModel)
    var search by remember { mutableStateOf("") }
    var city by remember { mutableStateOf<String?>(null) }
    val schools = directory.schools
    val groups = remember(schools, search) { groupSchools(schools.orEmpty(), search) }
    val group = groups.firstOrNull { it.city == city } ?: groups.firstOrNull()
    val assignment = nav.assignment
    val recent = nav.recent.mapNotNull { id -> schools?.firstOrNull { it.id == id && it.id != assignment.school?.id } }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * .72f).dp
    ModalBottomSheet(onDismissRequest = { nav.sheetOpen = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxHeight).imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            item {
                SearchField(search, { search = it; city = null }, hint = "搜索辽宁高校", enabled = true)
            }
            if (search.isBlank()) {
                item {
                    SchoolSectionTitle("我的学校")
                    val home = assignment.school
                    if (home != null) SchoolRow(home.name, assignment.schoolSummary) { nav.visit(home) }
                    else TextButton(onClick = {
                        if (nav.assignmentError != null) nav.refresh++
                        else { nav.sheetOpen = false; nav.changeOpen = true }
                    }) { Text(if (nav.assignmentError != null) "重试加载我的学校" else "选择我的学校") }
                }
                if (recent.isNotEmpty()) {
                    item { SchoolSectionTitle("最近逛过") }
                    items(recent, key = { "recent:${it.id}" }) { school ->
                        SchoolRow(school.name, school.city) { nav.visit(school) }
                    }
                }
            }
            if (group != null) {
                item {
                    SchoolSectionTitle("按城市")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.selectableGroup()) {
                        items(groups, key = SchoolCity::city) { entry ->
                            SchoolChip("${entry.city.ifBlank { "其他" }} ${entry.schools.size}", entry.city == group.city) { city = entry.city }
                        }
                    }
                }
                items(group.schools, key = SchoolInfo::id) { school ->
                    SchoolRow(school.name, school.campuses.joinToString(" / ") { it.name }.ifBlank { school.cluster.orEmpty() }) {
                        nav.visit(school)
                    }
                }
            } else item { SchoolDirectoryStatus(directory) }
        }
    }
}

@Composable
private fun SchoolSectionTitle(text: String) {
    Text(text, Modifier.padding(top = 12.dp, bottom = 4.dp), color = AppColors.TextSecondary, fontSize = 13.sp)
}

@Composable
private fun SchoolDirectoryStatus(directory: SchoolDirectory) {
    val error = directory.error
    when {
        error != null -> {
            Text(error, Modifier.padding(vertical = 8.dp), color = AppColors.Danger)
            TextButton(onClick = { directory.attempt++ }) { Text("重试") }
        }
        directory.schools == null -> Text("正在加载学校名单…", Modifier.padding(vertical = 8.dp), color = AppColors.TextSecondary)
        else -> Text("没有匹配的学校", Modifier.padding(vertical = 8.dp), color = AppColors.TextSecondary)
    }
}

@Composable
private fun SchoolChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(label, Modifier.background(if (selected) AppColors.Accent else AppColors.ChipIdle, AppSurfaceCapsule)
            .padding(horizontal = 10.dp, vertical = 5.dp),
            color = if (selected) AppColors.OnAccent else if (enabled) AppColors.TextPrimary else AppColors.TextMuted,
            fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun SchoolRow(name: String, summary: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).background(AppColors.ChipIdle, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
            Text(name.take(1), color = AppColors.AccentInk, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(name, color = AppColors.TextPrimary, fontWeight = FontWeight.Medium)
            if (summary.isNotBlank()) Text(summary, color = AppColors.TextSecondary, fontSize = 12.sp)
        }
    }
    HorizontalDivider(color = AppColors.Divider)
}
