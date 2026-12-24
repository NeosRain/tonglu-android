package cn.tonglu.app.data.books

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.TongluApi
import cn.tonglu.app.notify.IslandAdapter
import cn.tonglu.app.notify.IslandContent
import cn.tonglu.app.notify.IslandScene
import cn.tonglu.app.notify.IslandSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 快递代取的实时活动：我发的单和我接的单，有未完成的就隔一阵查一次。 */
internal object CourierActivities {
    private const val WORK = "courier-live-activity"
    private val lock = Mutex()
    private val api by lazy { ApiFactory.create() }

    suspend fun refresh(context: Context, repository: BooksMarketSource? = null): Unit =
        withContext(Dispatchers.IO) { lock.withLock {
            val work = WorkManager.getInstance(context)
            val prefs = context.getSharedPreferences(WORK, Context.MODE_PRIVATE)
            val store = SessionStore(context)
            val session = store.read()
            fun clear() {
                work.cancelUniqueWork(WORK)
                IslandAdapter.cancelAll(context, IslandScene.Courier)
                prefs.edit().clear().apply()
            }
            if (session == null || !IslandSettings.read(context).allows(IslandScene.Courier)) return@withLock clear()
            if (prefs.getString("session", null) != session.sessionId) clear()

            suspend fun <T> request(block: suspend TongluApi.(String) -> T): T =
                if (repository != null) repository.call(block) else api.block("Bearer ${session.token}")
            val orders = try {
                request { courierOrders(it, "sent") } + request { courierOrders(it, "taken") }
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                Log.w("CourierActivity", "读取快递订单失败（${error.javaClass.simpleName}）")
                return@withLock
            } catch (error: HttpException) {
                Log.w("CourierActivity", "读取快递订单失败（HTTP ${error.code()}）")
                if (error.code() == 401) clear()
                return@withLock
            }
            // 请求期间可能换了账号或关了开关。
            if (store.read()?.sessionId != session.sessionId ||
                !IslandSettings.read(context).allows(IslandScene.Courier)) return@withLock

            val now = System.currentTimeMillis()
            val rows = orders.map { it to courierUtc().parse(it.dueAt)!!.time }
            val shown = mutableSetOf<String>()
            for ((order, due) in rows) {
                val spec = IslandContent.courier(order, due, now) ?: continue
                shown += order.id
                IslandAdapter.publish(context, IslandScene.Courier, spec, tag = order.id)
            }
            for (id in prefs.getStringSet("shown", emptySet()).orEmpty() - shown) {
                IslandAdapter.publish(context, IslandScene.Courier, null, tag = id)
            }
            prefs.edit().putString("session", session.sessionId).putStringSet("shown", shown).apply()

            if (rows.none { (order, due) -> IslandContent.courierPending(order, due, now) }) work.cancelUniqueWork(WORK)
            else work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CourierPollWorker>(15, TimeUnit.MINUTES)
                    .setInitialDelay(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build())
        } }
}

class CourierPollWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        CourierActivities.refresh(applicationContext)
        return Result.success()
    }
}
