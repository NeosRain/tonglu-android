package cn.tonglu.app.ui.books

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.HeaderSearchColors
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.glass.TopEdgeContentLayout
import cn.tonglu.app.ui.glass.topEdgeFade
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
internal fun BooksTabs(courier: Boolean, select: (Boolean) -> Unit, modifier: Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BookChip("二手书", { select(false) }, selected = !courier)
        BookChip("快递员", { select(true) }, selected = courier)
    }
}

private enum class CourierList(val key: String, val label: String) {
    Open("open", "本校待接"), Sent("sent", "我发的"), Taken("taken", "我接的"),
}

@Composable
internal fun CourierHome(
    repository: BooksRepository?,
    onLogin: () -> Unit,
    onBooks: () -> Unit,
    topInset: Dp,
    bottomInset: Dp,
    gutter: Dp,
    backdrop: LayerBackdrop?,
    headerBackdrop: LayerBackdrop?,
) {
    var list by rememberSaveable { mutableStateOf(CourierList.Open) }
    var query by rememberSaveable { mutableStateOf("") }
    var posting by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val operation = remember { BookOperation() }
    val scope = rememberCoroutineScope()
    val result = if (repository != null && !posting) bookLoad(repository, list, revision) {
        repository.call { courierOrders(it, list.key) }
    } else null
    fun submit(target: CourierList, request: suspend () -> Unit) {
        scope.launch {
            operation.run(onCampus = {}, onConflict = { revision++ }, block = request) {
                list = target
                posting = false
                query = ""
                revision++
            }
        }
    }

    TopEdgeContentLayout(backdrop != null, header = {
        Column(Modifier.fillMaxWidth().padding(top = topInset)
            .then(if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier)) {
            GlassTopBar(Modifier.padding(horizontal = gutter)) {
                BooksTabs(true, { if (!it && !operation.busy) onBooks() }, Modifier.weight(1f))
                TextButton(enabled = !operation.busy, onClick = {
                    if (repository == null) onLogin() else {
                        operation.error = null
                        posting = !posting
                    }
                }) { Text(if (posting) "返回订单" else "+ 发单") }
            }
            if (!posting && repository != null) {
                Row(Modifier.padding(horizontal = gutter), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, { query = it }, Modifier.weight(1f), hint = "搜索驿站 / 宿舍楼",
                        headerColors = HeaderSearchColors(BooksColors.slip, BooksColors.ink))
                    TextButton(onClick = { revision++ }) { Text("刷新") }
                }
                Row(Modifier.padding(horizontal = gutter).horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CourierList.entries.forEach { choice ->
                        if (choice == CourierList.Sent) {
                            Text("我的订单", Modifier.align(Alignment.CenterVertically), color = BooksColors.secondary,
                                style = MaterialTheme.typography.labelMedium)
                        }
                        BookChip(choice.label, {
                            list = choice
                            query = ""
                            operation.error = null
                        }, selected = choice == list, enabled = !operation.busy)
                    }
                }
            }
        }
    }) { headerHeight ->
        key(posting, list) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().topEdgeFade(headerHeight)
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop).background(BooksColors.ground) else Modifier),
                contentPadding = PaddingValues(gutter, headerHeight + 8.dp, gutter, bottomInset + 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text("跑腿费由双方直接结算，平台不收取任何费用\n跑腿费 100% 归接单同学",
                        Modifier.fillMaxWidth().background(BooksColors.accentSurface, RoundedCornerShape(12.dp)).padding(12.dp),
                        color = BooksColors.accent, style = MaterialTheme.typography.bodyMedium)
                }
                if (repository == null) {
                    item { BookActionButton("登录查看本校订单", onLogin) }
                } else if (posting) {
                    item {
                        CourierForm(operation) { input ->
                            submit(CourierList.Sent) { repository.call { createCourierOrder(it, input) } }
                        }
                    }
                } else {
                    operation.error?.let { message -> item { BookErrorText(message) } }
                    val orders = result?.value
                    when {
                        result?.error != null -> item { BookErrorText(result.error.message) { revision++ } }
                        orders == null -> item { BookLoading() }
                        else -> {
                            val text = query.trim()
                            val visible = orders.filter { it.pickup.contains(text, true) || it.destination.contains(text, true) }
                            if (visible.isEmpty()) item { Text(if (text.isEmpty()) "暂无订单" else "没有匹配的订单") }
                            items(visible, key = { it.id }) { order ->
                                CourierCard(order, operation.busy) { action ->
                                    val target = if (action == CourierAction.Accept) CourierList.Taken else list
                                    submit(target) {
                                        repository.call { changeCourierOrder(it, order.id, CourierChange(action.key)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun courierUtc() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}

private fun courierTime(date: Date): String {
    val day = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
    val pattern = if (day.format(date) == day.format(Date())) "今天 HH:mm" else "M月d日 HH:mm"
    return SimpleDateFormat(pattern, Locale.CHINA).format(date)
}

@Composable
private fun CourierCard(order: CourierOrder, busy: Boolean, onAction: (CourierAction) -> Unit) {
    val status = when (order.status) {
        "OPEN" -> "待接单"
        "ACCEPTED" -> "已接单"
        "DELIVERED" -> "已送达"
        "COMPLETED" -> "已完成"
        "CANCELLED" -> "已取消"
        else -> order.status
    }
    Column(Modifier.fillMaxWidth().background(BooksColors.slip, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${order.pickup} → ${order.destination}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(courierFee(order.feeCents), color = BooksColors.accent, style = MaterialTheme.typography.titleMedium)
        }
        val due = remember(order.dueAt) { courierUtc().parse(order.dueAt)!! }
        Text("${order.parcel} · ${courierTime(due)} 前送达", color = BooksColors.secondary)
        order.codeSuffix?.let { Text("取件码尾号 $it") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(status, Modifier.weight(1f), color = BooksColors.secondary)
            courierAction(order.status, order.mine)?.let { action ->
                if (action == CourierAction.Accept) {
                    BookActionButton(action.label, { onAction(action) }, enabled = !busy)
                } else BookChip(action.label, { onAction(action) }, enabled = !busy)
            }
        }
    }
}

@Composable
private fun CourierForm(operation: BookOperation, submit: (CreateCourierOrder) -> Unit) {
    val context = LocalContext.current
    var pickup by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var parcel by rememberSaveable { mutableStateOf("") }
    var fee by rememberSaveable { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var due by rememberSaveable { mutableLongStateOf(0L) }
    val cents = courierCents(fee)
    val ready = pickup.isNotBlank() && destination.isNotBlank() && parcel.isNotBlank() &&
        cents != null && suffix.isNotEmpty() && due > System.currentTimeMillis()
    BookSection {
        Text("发单", style = MaterialTheme.typography.titleLarge)
        Text("地点和物品规格对本校可见，请勿填写完整取件码或联系方式。", color = BooksColors.secondary)
        BookField("取件点", pickup, { pickup = it }, 80)
        BookField("送达点", destination, { destination = it }, 80)
        BookField("物品规格", parcel, { parcel = it }, 40)
        BookSecondaryButton(if (due == 0L) "选择期望送达时间" else courierTime(Date(due)) + " 前送达", {
            val cal = Calendar.getInstance()
            if (due != 0L) cal.timeInMillis = due else cal.add(Calendar.HOUR_OF_DAY, 1)
            DatePickerDialog(context, { _, year, month, day ->
                TimePickerDialog(context, { _, hour, minute ->
                    cal.set(year, month, day, hour, minute, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    due = cal.timeInMillis
                }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
                datePicker.minDate = System.currentTimeMillis()
            }.show()
        })
        BookField("跑腿费（元，最低 0.01，最多两位小数）", fee, { fee = it }, 11,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        BookField("取件码尾号（1–4 位数字，仅双方可见）", suffix,
            { value -> if (value.all { it in '0'..'9' }) suffix = value }, 4,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        if (!ready) Text("请填全信息，检查金额并选择未来的送达时间", color = BooksColors.secondary)
        BookErrorText(operation.error)
        BookActionButton(if (operation.busy) "发单中…" else "确认发单", {
            submit(CreateCourierOrder(pickup.trim(), destination.trim(), parcel.trim(),
                courierUtc().format(Date(due)), requireNotNull(cents), suffix))
        }, Modifier.fillMaxWidth(), enabled = ready && !operation.busy)
    }
}
