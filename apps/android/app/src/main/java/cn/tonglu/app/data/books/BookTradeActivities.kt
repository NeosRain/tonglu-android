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
import cn.tonglu.app.notify.IslandBook
import cn.tonglu.app.notify.IslandContent
import cn.tonglu.app.notify.IslandScene
import cn.tonglu.app.notify.IslandSettings
import cn.tonglu.app.notify.bookTradePollMinutes
import cn.tonglu.app.notify.unfinished
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object BookTradeActivities {
    private const val WORK = "book-trade-live-activity"
    private val lock = Mutex()
    private val api by lazy { ApiFactory.create() }

    suspend fun refresh(context: Context, repository: BooksRepository? = null): Unit =
        withContext(Dispatchers.IO) { lock.withLock {
            val work = WorkManager.getInstance(context)
            val prefs = context.getSharedPreferences(WORK, Context.MODE_PRIVATE)
            val store = SessionStore(context)
            val session = store.read()
            val sessionId = session?.sessionId
            if (prefs.getString("session", null) != sessionId) {
                IslandAdapter.cancelAll(context, IslandScene.BookTrade)
                prefs.edit().clear().putString("session", sessionId).apply()
            }
            if (session == null || !IslandSettings.read(context).allows(IslandScene.BookTrade)) {
                work.cancelUniqueWork(WORK)
                IslandAdapter.cancelAll(context, IslandScene.BookTrade)
                return@withLock
            }

            // Foreground entry uses the repository's authorization and renewal path.
            // The cold worker reads with the current access token and leaves renewal to the active session.
            suspend fun <T> request(block: suspend TongluApi.(String) -> T): T =
                if (repository != null) repository.call(block) else api.block("Bearer ${session.token}")

            var complete = true
            suspend fun <T> part(block: suspend TongluApi.(String) -> T): T? = try {
                request(block)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                complete = false
                Log.w("BookTradeActivity", "读取二手书交易失败（${error.javaClass.simpleName}）")
                null
            } catch (error: HttpException) {
                complete = false
                Log.w("BookTradeActivity", "读取二手书交易失败（HTTP ${error.code()}）")
                if (error.code() == 401) throw error
                null
            }

            val trades = mutableListOf<Trade>()
            try {
                part { myBookRequests(it) }.orEmpty().forEach { row ->
                    trades += Trade(row, row.listing, seller = false)
                }
                val trackedListings = prefs.getStringSet("seller-listings", emptySet()).orEmpty()
                val listings = part { myBookListings(it) }
                listings.orEmpty().filter { listing ->
                    listing.status == BookListingStatus.ON_SALE || listing.status == BookListingStatus.RESERVED ||
                        listing.id in trackedListings
                }.forEach { listing ->
                    part { bookRequests(it, listing.id) }.orEmpty().forEach { row ->
                        trades += Trade(row, listing, seller = true)
                    }
                }
            } catch (error: HttpException) {
                Log.w("BookTradeActivity", "读取二手书交易失败（HTTP ${error.code()}）")
                if (store.read()?.sessionId == sessionId) IslandAdapter.cancelAll(context, IslandScene.BookTrade)
                return@withLock
            }

            if (store.read()?.sessionId != sessionId ||
                !IslandSettings.read(context).allows(IslandScene.BookTrade)) return@withLock

            val now = System.currentTimeMillis()
            val previous = prefs.getStringSet("active", emptySet()).orEmpty()
            val seen = prefs.all.filterKeys { it.startsWith("seen.") }.mapNotNull { (key, value) ->
                TradeSeen.parse(value as? String)?.let { key.removePrefix("seen.") to it }
            }.toMap().toMutableMap()
            val current = trades.filter { it.request.status.unfinished }.map { it.request.id }.toSet()
            val known = trades.map { it.request.id }.toSet()
            if (complete) seen.keys.retainAll(known)
            for (trade in trades) {
                val row = trade.request
                val state = TradeSeen.next(seen[row.id], row.status, now)
                seen[row.id] = state
                val listing = trade.listing
                val title = listing?.book?.title
                val spec = if (listing != null && title != null) IslandContent.book(
                    IslandBook(listing.id, title, listing.price, row.status, trade.seller, state.at,
                        canContact = if (trade.seller) !row.buyerContact.isNullOrBlank() else
                            row.status == BookRequestStatus.ACCEPTED, requestId = row.id),
                    now,
                ) else null
                IslandAdapter.publish(context, IslandScene.BookTrade, spec, tag = row.id)
            }
            if (complete) for (id in previous - known) {
                IslandAdapter.publish(context, IslandScene.BookTrade, null, tag = id)
            }

            val active = if (complete) current else current + (previous - known)
            val sellerListings = trades.filter { it.seller && it.request.status.unfinished }.map { it.request.listingId }.toSet()
            val editor = prefs.edit().putStringSet("active", active).putStringSet("seller-listings",
                if (complete) sellerListings else sellerListings + prefs.getStringSet("seller-listings", emptySet()).orEmpty())
            prefs.all.keys.filter { it.startsWith("seen.") || it.startsWith("terminal.") }.forEach { editor.remove(it) }
            seen.forEach { (id, state) -> editor.putString("seen.$id", state.text()) }
            editor.apply()

            val statuses = trades.map { it.request.status } +
                if (active.any { it !in current }) listOf(BookRequestStatus.PENDING) else emptyList()
            val minutes = bookTradePollMinutes(true, statuses)
            if (minutes == null) work.cancelUniqueWork(WORK)
            else work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BookTradePollWorker>(minutes, TimeUnit.MINUTES)
                    .setInitialDelay(minutes, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build())
        } }

    private data class Trade(val request: BookRequest, val listing: BookListing?, val seller: Boolean)
}

/** 一笔交易最近的状态，以及第一次看到它变成这样的时间。 */
internal data class TradeSeen(val status: BookRequestStatus, val at: Long) {
    fun text() = "${status.name}|$at"

    companion object {
        fun parse(text: String?): TradeSeen? {
            val (name, at) = text?.split('|')?.takeIf { it.size == 2 } ?: return null
            val status = BookRequestStatus.entries.firstOrNull { it.name == name } ?: return null
            return TradeSeen(status, at.toLongOrNull() ?: return null)
        }

        /** 第一次见到就已经结束的旧交易不提醒，所以时间记为 0。 */
        fun next(previous: TradeSeen?, status: BookRequestStatus, now: Long): TradeSeen = when {
            previous?.status == status -> previous
            previous == null && !status.unfinished -> TradeSeen(status, 0)
            else -> TradeSeen(status, now)
        }
    }
}

class BookTradePollWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        BookTradeActivities.refresh(applicationContext)
        return Result.success()
    }
}
