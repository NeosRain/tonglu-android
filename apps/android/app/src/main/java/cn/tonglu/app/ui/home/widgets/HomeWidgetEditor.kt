package cn.tonglu.app.ui.home.widgets

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.JsonParseException
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.homeWidgetPreferences by preferencesDataStore(name = "home_widgets")
private val layoutKey = stringPreferencesKey("layout")

internal class HomeWidgetEditor(
    context: Context,
    private val scope: CoroutineScope,
    private val draftState: MutableState<HomeWidgetLayout?>,
) {
    private val store = context.applicationContext.homeWidgetPreferences
    private var saved by mutableStateOf<HomeWidgetLayout?>(null)
    private var draft by draftState
    private val editingState = derivedStateOf { draft != null }
    private var writing by mutableStateOf(false)
    var readAttempt by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val layout get() = draft ?: saved ?: HomeWidgetLayout.Default
    val editing get() = editingState.value
    val loaded get() = saved != null
    val canEdit get() = loaded && !writing

    suspend fun load() {
        error = null
        try {
            saved = store.data.first()[layoutKey]?.let(HomeWidgetLayoutJson::decode) ?: HomeWidgetLayout.Default
        } catch (failure: IOException) {
            failed("读取首页布局失败", failure)
        } catch (failure: JsonParseException) {
            failed("首页布局无法读取", failure)
        }
    }

    fun begin() {
        if (canEdit && !editing) draft = saved
    }

    fun update(change: (HomeWidgetLayout) -> HomeWidgetLayout) {
        if (canEdit) draft = draft?.let(change)
    }

    fun finish() {
        val modified = draft ?: return
        if (!canEdit) return
        error = null
        if (modified == saved) {
            draft = null
            return
        }
        writing = true
        scope.launch {
            try {
                store.edit { it[layoutKey] = HomeWidgetLayoutJson.encode(modified) }
                saved = modified
                draft = null
            } catch (failure: IOException) {
                failed("保存首页布局失败，可再次点完成重试", failure)
            } finally {
                writing = false
            }
        }
    }

    fun retryLoad() { readAttempt++ }

    private fun failed(message: String, failure: Exception) {
        Log.w("HomeWidgetEditor", message, failure)
        error = message
    }
}

@Composable
internal fun rememberHomeWidgetEditor(): HomeWidgetEditor {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val draft = rememberSaveable(stateSaver = Saver<HomeWidgetLayout?, String>(
        save = { it?.let(HomeWidgetLayoutJson::encode) },
        restore = HomeWidgetLayoutJson::decode,
    )) { mutableStateOf<HomeWidgetLayout?>(null) }
    val editor = remember(context, scope, draft) { HomeWidgetEditor(context, scope, draft) }
    LaunchedEffect(editor, editor.readAttempt) { editor.load() }
    return editor
}
