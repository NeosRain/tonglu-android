package cn.tonglu.app.ui.media

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.ThemeMode
import cn.tonglu.app.ui.theme.ThemeAccent

internal fun applyMatisseAppearance(context: Context, component: ComponentName?) {
    val application = context.applicationContext as Application
    val target = checkNotNull(component)
    application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        private fun configure(activity: Activity) {
            if (activity.componentName != target) return
            application.unregisterActivityLifecycleCallbacks(this)
            activity.setTheme(when (ThemeAccent.palette) {
                AppPalette.Moss -> R.style.Theme_Tonglu_Matisse_Moss
                AppPalette.Mist -> R.style.Theme_Tonglu_Matisse_Mist
                AppPalette.Ember -> R.style.Theme_Tonglu_Matisse_Ember
            })
            (activity as AppCompatActivity).delegate.localNightMode = when (AppTheme.modeState) {
                ThemeMode.Dark -> AppCompatDelegate.MODE_NIGHT_YES
                ThemeMode.Light -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.System -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        }

        override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) = configure(activity)
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (Build.VERSION.SDK_INT < 29) configure(activity)
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    })
}
