package cn.tonglu.app.data.community

import android.content.Context
import androidx.annotation.Keep
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

@Keep
internal data class TopicVisit(val id: String, val name: String, val viewedAt: Long, val icon: String = "#")

private const val TOPIC_HISTORY_LIMIT = 100
private val topicHistoryLock = Any()

internal class TopicHistoryStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
) {
    private val gson = Gson()
    private val type = object : TypeToken<List<TopicVisit>>() {}.type

    fun all(): List<TopicVisit> = synchronized(topicHistoryLock) { readVisits() }

    fun record(visit: TopicVisit) {
        synchronized(topicHistoryLock) {
            save((listOf(visit) + readVisits()).sortedByDescending { it.viewedAt }
                .distinctBy { it.id }.take(TOPIC_HISTORY_LIMIT))
        }
    }

    fun remove(id: String): List<TopicVisit> = synchronized(topicHistoryLock) {
        save(readVisits().filterNot { it.id == id })
    }

    fun clear(): List<TopicVisit> = synchronized(topicHistoryLock) { save(emptyList()) }

    private fun readVisits(): List<TopicVisit> = read()?.let { gson.fromJson<List<TopicVisit>>(it, type) }.orEmpty()

    private fun save(visits: List<TopicVisit>): List<TopicVisit> {
        write(gson.toJson(visits))
        return visits
    }
}

internal fun topicHistoryStore(context: Context): TopicHistoryStore {
    val preferences = context.applicationContext.getSharedPreferences("community_topic_history", Context.MODE_PRIVATE)
    return TopicHistoryStore(
        read = { preferences.getString("visits", null) },
        write = { check(preferences.edit().putString("visits", it).commit()) { "本机话题浏览记录写入失败" } },
    )
}
