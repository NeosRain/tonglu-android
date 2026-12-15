package cn.tonglu.app.ui.books

import cn.tonglu.app.ui.publishModifier
import cn.tonglu.app.ui.mainHeaderFade
import cn.tonglu.app.ui.OriginAlertDialog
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

    Box(Modifier.fillMaxSize()) {
        TopEdgeContentLayout(backdrop != null, header = {
            Column(Modifier.fillMaxWidth().mainHeaderFade().padding(top = topInset)
                .then(if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier)) {
                BooksTopBar("快递员", onBack = null, titleContent = {
                    BooksTabs(true, { if (!it && !operation.busy) onBooks() }, Modifier.weight(1f))
                }) {
                    if (posting) TextButton(enabled = !operation.busy, onClick = {
                        operation.error = null
                        posting = false
                    }) { Text("返回订单") }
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
                    contentPadding = PaddingValues(gutter, headerHeight + 8.dp, gutter, bottomInset + if (posting) 24.dp else 64.dp),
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
                                if (visible.isEmpty()) item {
                                    if (text.isEmpty()) BookEmptyState("暂无订单", "有新订单时会显示在这里", "刷新", { revision++ })
                                    else BookEmptyState("没有匹配的订单", "试试其他驿站或宿舍楼", "清空搜索", { query = "" })
                                }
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
        if (!posting && !operation.busy) cn.tonglu.app.ui.MainPublishButton("发单", publishModifier(bottomInset)) {
            if (repository == null) onLogin() else {
                operation.error = null
                posting = true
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
    var confirming by remember(order.id, order.status) { mutableStateOf(false) }
    val due = remember(order.dueAt) { courierUtc().parse(order.dueAt)!! }
    val clock by rememberDeadline(due.time)
    val expired = clock >= due.time
    val status = if (expired && order.status == "OPEN") "已过期" else when (order.status) {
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
        Text("${order.parcel} · ${courierTime(due)} 前送达", color = BooksColors.secondary)
        order.codeSuffix?.let { Text("取件码尾号 $it") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(status, Modifier.weight(1f), color = BooksColors.secondary)
            availableCourierAction(order.status, order.mine, due.time, clock)?.let { action ->
                if (action == CourierAction.Accept) {
                    BookActionButton(action.label, { confirming = true }, enabled = !busy)
                } else BookChip(action.label, { confirming = true }, enabled = !busy)
                if (confirming) OriginAlertDialog(
                    onDismissRequest = { confirming = false },
                    title = { Text(action.label) },
                    text = {
                        val note = when (action) {
                            CourierAction.Accept -> "接单后请按时送达，费用由双方直接结算。"
                            CourierAction.Cancel -> "撤单后将不再接受接单。"
                            CourierAction.Deliver -> "请确认已送达，等待发单人核收。"
                            CourierAction.Complete -> "请确认已收到物品并核对费用。"
                        }
                        Text("${order.pickup} → ${order.destination}\n${courierTime(due)} 前送达 · ${courierFee(order.feeCents)}\n$note")
                    },
                    confirmButton = {
                        TextButton(enabled = !busy, onClick = {
                            closeWith { confirming = false; onAction(action) }
                        }) { Text("确认") }
                    },
                    dismissButton = { TextButton(onClick = { closeWith { confirming = false } }) { Text("返回") } },
                )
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
    val clock by rememberDeadline(due)
    val expired = clock >= due
    val ready = pickup.isNotBlank() && destination.isNotBlank() && parcel.isNotBlank() &&
        cents != null && suffix.isNotEmpty() && !expired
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
        if (ready) {
            Text("${pickup.trim()} → ${destination.trim()} · ${courierFee(requireNotNull(cents))}",
                fontWeight = FontWeight.SemiBold)
            Text("接单后不能自行撤单，请核对时间和费用。", color = BooksColors.secondary)
        } else if (due > 0 && expired) {
            Text("送达时间已过，请重新选择", color = BooksColors.secondary)
        } else Text("请填全信息，检查金额并选择未来的送达时间", color = BooksColors.secondary)
        BookErrorText(operation.error)
        BookActionButton(if (operation.busy) "发单中…" else "确认发单", {
            submit(CreateCourierOrder(pickup.trim(), destination.trim(), parcel.trim(),
                courierUtc().format(Date(due)), requireNotNull(cents), suffix))
        }, Modifier.fillMaxWidth(), enabled = ready && !operation.busy)
    }
}

@Composable
private fun rememberDeadline(due: Long) = key(due) {
    produceState(initialValue = System.currentTimeMillis()) {
        kotlinx.coroutines.delay((due - System.currentTimeMillis()).coerceAtLeast(0L))
        value = System.currentTimeMillis()
    }
}
