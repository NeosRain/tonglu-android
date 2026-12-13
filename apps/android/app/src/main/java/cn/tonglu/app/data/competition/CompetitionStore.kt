package cn.tonglu.app.data.competition

import android.content.Context
import android.util.Log
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.TongluApi
import cn.tonglu.app.data.toFriendlyMessage
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

internal suspend fun TongluApi.fetchCompetitions(schoolId: String): RemoteCompetitionCatalog =
    competitions(schoolId).also { require(it.schoolId == schoolId) { "竞赛目录学校不匹配" } }

/**
 * 竞赛目录的本地通道（`docs/plan/56` §2.3）。
 *
 * 照 `ExamCalendarFeed` 的做法：**公开读 + 本地缓存 + 三级回退**
 * （服务端 → 上次成功的本地缓存 → 空）。**不自动下载**（不替用户花流量），
 * 由 App 在联网时顺带同步一次。
 *
 * 缓存文件里存的是**净化后的** [CompetitionDirectory]，包括服务端的年份分组 ——
 * 这样即使服务端后来换了字段名，本地这份也是上次读得懂的形态，
 * 不会出现「断网时界面空白」。
 */
internal class CompetitionCatalog(private val schoolId: String?) {

    private val TAG = "CompetitionCatalog"

    private val _catalog = MutableStateFlow<CompetitionDirectory?>(null)
    val catalog: StateFlow<CompetitionDirectory?> = _catalog

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun current(context: Context): List<Competition> =
        (_catalog.value ?: readLocal(context))?.items.orEmpty()

    /** 同步一次。失败**不抛**，只是这轮没拿到 —— 上层继续用本地那份。 */
    suspend fun sync(context: Context, api: TongluApi): Boolean = withContext(Dispatchers.IO) {
        _error.value = null
        try {
            val remote = api.fetchCompetitions(schoolId ?: return@withContext false)
            require(remote.items != null || (remote.active != null && remote.expiredByYear != null)) { "竞赛目录缺少列表字段" }
            val directory = remote.toDirectory()
            val revision = remote.revision.orEmpty()
            // 成功返回的空目录也是有效快照，允许后台撤下全部赛事。
            val changed = revision != readRevision(context) || _catalog.value != directory
            writeLocal(context, revision, directory)
            _catalog.value = directory
            Log.i(TAG, "竞赛目录同步成功：${directory.items.size} 场，revision=$revision")
            changed
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (cause: Exception) {
            _error.value = cause.toFriendlyMessage()
            Log.w(TAG, "拉竞赛目录失败，保留上次数据", cause)
            false
        }
    }

    /** 冷启动时先装上本地缓存的那份。 */
    fun prime(context: Context) {
        if (_catalog.value == null) _catalog.value = readLocal(context)
    }

    /** 退出登录 / 清缓存时用。 */
    fun clear(context: Context) {
        _catalog.value = null
        _error.value = null
        runCatching { file(context).delete() }.onFailure { Log.i(TAG, "清竞赛缓存失败：${it.message}") }
    }

    // ------------------------------------------------------------------ 本地

    private fun dir(context: Context) = File(context.filesDir, "competition").also { it.mkdirs() }

    private fun file(context: Context) = File(dir(context), "catalog-${android.net.Uri.encode(schoolId)}.json")

    private data class Cached(
        val schoolId: String?,
        val revision: String? = null,
        val items: List<Competition>? = null,
        val directory: CompetitionDirectory? = null,
    )

    private fun readCached(context: Context): Cached? {
        val source = file(context)
        if (!source.exists()) return null
        return try {
            Gson().fromJson(source.readText(), Cached::class.java)?.takeIf { schoolId != null && it.schoolId == schoolId }
        } catch (cause: Exception) {
            Log.w(TAG, "读取竞赛缓存失败", cause)
            null
        }
    }

    private fun readLocal(context: Context): CompetitionDirectory? = readCached(context)?.let { cached ->
        cached.directory ?: cached.items?.let { CompetitionDirectory(it, emptyList()) }
    }

    private fun readRevision(context: Context): String? = readCached(context)?.revision

    private fun writeLocal(context: Context, revision: String, directory: CompetitionDirectory) {
        runCatching {
            dir(context)
            val tmp = File(dir(context), file(context).name + ".tmp")
            tmp.writeText(Gson().toJson(Cached(schoolId = schoolId, revision = revision, directory = directory)))
            val dest = file(context)
            if (tmp.renameTo(dest)) Unit else dest.writeText(tmp.readText())
            tmp.delete()
        }.onFailure { Log.i(TAG, "写竞赛缓存失败：${it.message}") }
    }
}

/**
 * 我的竞赛订阅（`docs/plan/56` §2.3）。
 *
 * **服务端是唯一真相**：订阅要跨设备、要有提醒，就不能只存本机 ——
 * 所以这里**不**做本地缓存，每次读都打服务端（列表很小，一条请求）。
 * 只把「上一次拿到的那份」放内存，供界面在请求返回前先渲染。
 *
 * 订阅与「我的日程」里的考试是两类：考试是用户自己敲的（本机），
 * 竞赛订阅是跟着账号走的（云端）。
 */
class CompetitionSubscriptionStore private constructor(private val context: Context) {

    private val _subs = MutableStateFlow<List<Subscription>?>(null)
    val subscriptions: StateFlow<List<Subscription>?> = _subs

    /** 订阅由账号持有，桌面与提醒只展示当前学校。 */
    internal fun selectSchool(schoolId: String?) {
        val owner = SessionStore.currentOwner(context)
        if (owner == SessionStore.LOCAL_OWNER) return
        val prefs = context.getSharedPreferences("tonglu_school", Context.MODE_PRIVATE)
        prefs.edit().putString("$owner:competitionSchool", schoolId).apply()
        cn.tonglu.app.notify.DeadlineReminder.scheduleAllAsync(context, CompetitionMirror.read(context, owner))
    }

    private fun publish(owner: String, subscriptions: List<Subscription>) {
        CompetitionMirror.write(context, owner, subscriptions)
        cn.tonglu.app.notify.DeadlineReminder.scheduleAllAsync(context, CompetitionMirror.read(context, owner))
    }

    /** 最近一次操作的结果文案（成功/失败），界面读它来 toast。 */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun consumeMessage() { _message.value = null }

    suspend fun refresh(api: TongluApi, bearer: String): Boolean = withContext(Dispatchers.IO) {
        val owner = SessionStore.currentOwner(context)
        if (owner == SessionStore.LOCAL_OWNER) return@withContext false
        runCatching { api.mySubscriptions(bearer) }.fold(
            onSuccess = {
                if (owner != SessionStore.currentOwner(context)) return@fold false
                _subs.value = it.items.orEmpty().mapNotNull { item -> item.toSubscription() }
                // 兑现「截止前会提醒你」：订阅列表一变就重排截止提醒（订阅 / 取消都会走到这里）。
                // 落一份本机镜像：桌面小组件读订阅只能走盘上（打不了网络，也不该打）。
                // 按身份分桶存 —— 换账号后小部件不能显示上一个人的竞赛。
                publish(owner, _subs.value.orEmpty())
                true
            },
            onFailure = {
                Log.i("CompetitionSubs", "拉订阅失败：${it.message}")
                false
            },
        )
    }

    /**
     * 订阅 / 取消。
     *
     * 服务端拒绝**必须把原话说出来** —— 最典型的是「未核实的期限不能订阅」，
     * 吞掉就变成「点了没反应」。
     */
    suspend fun setEnabled(api: TongluApi, bearer: String, eventId: String, deadlineId: String, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val owner = SessionStore.currentOwner(context)
            if (owner == SessionStore.LOCAL_OWNER) return@withContext false
            runCatching { api.setSubscription(bearer, SubscriptionRequest(eventId, deadlineId, enabled)) }.fold(
                onSuccess = {
                    if (owner != SessionStore.currentOwner(context)) return@fold false
                    if (!enabled) {
                        val remaining = (_subs.value ?: CompetitionMirror.readAll(context, owner))
                            .filterNot { it.eventId == eventId && it.deadlineId == deadlineId }
                        _subs.value = remaining
                        publish(owner, remaining)
                    }
                    _message.value = if (enabled) "已订阅，截止前会提醒你" else "已取消订阅"
                    refresh(api, bearer)
                    true
                },
                onFailure = { error ->
                    _message.value = error.toFriendlyMessage()
                    false
                },
            )
        }

    /** 换账号时不要看到上一个人的订阅。 */
    fun clear() {
        _subs.value = null
        // 空列表排一次 = 取消全部截止闹钟 + 清快照，不给上一个人留提醒。
        cn.tonglu.app.notify.DeadlineReminder.scheduleAllAsync(context, emptyList())
        // 本机镜像同理：不删的话桌面小组件还会显示上一个人的竞赛。
        CompetitionMirror.clear(context)
    }

    companion object {
        @Volatile private var instance: CompetitionSubscriptionStore? = null

        fun get(context: Context): CompetitionSubscriptionStore =
            instance ?: synchronized(this) {
                instance ?: CompetitionSubscriptionStore(context.applicationContext).also { instance = it }
            }
    }
}
