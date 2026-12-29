package com.shaanguard.studyfocus

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.accessibility.AccessibilityManager
import android.widget.RemoteViews

internal enum class AdminState { ACTIVE, INACTIVE, UNAVAILABLE }
internal enum class AdminAction { PROMPT_OPENED, ALREADY_ACTIVE, REMOVAL_REQUESTED, ALREADY_INACTIVE, UNAVAILABLE }

/**
 * All privileges are independently optional. These methods open Android's own consent pages;
 * they cannot grant privileges. There is no device owner, package hiding, launcher replacement,
 * uninstall interception, notification listener, background polling or background worker.
 */
object Platform {
    private fun admin(context: Context) = ComponentName(context, FocusAdminReceiver::class.java)

    /** Unknown/unsupported is not evidence of either activation or deactivation. */
    internal fun adminState(context: Context): AdminState = try {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        when {
            dpm == null -> AdminState.UNAVAILABLE
            dpm.isAdminActive(admin(context)) -> AdminState.ACTIVE
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_DEVICE_ADMIN) -> AdminState.INACTIVE
            else -> AdminState.UNAVAILABLE
        }
    } catch (_: RuntimeException) { AdminState.UNAVAILABLE }

    /** Compatibility helper: only a positively confirmed active component is true. */
    fun isAdmin(context: Context): Boolean = adminState(context) == AdminState.ACTIVE

    /** Opening the stock consent prompt is not a grant. Re-read after returning. */
    internal fun setupAdmin(activity: Activity): AdminAction {
        return try {
            val dpm = activity.getSystemService(DevicePolicyManager::class.java) ?: return AdminAction.UNAVAILABLE
            if (dpm.isAdminActive(admin(activity))) return AdminAction.ALREADY_ACTIVE
            if (!activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_DEVICE_ADMIN))
                return AdminAction.UNAVAILABLE
            if (open(activity, Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(activity))
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, activity.getString(R.string.admin_description))
            })) AdminAction.PROMPT_OPENED else AdminAction.UNAVAILABLE
        } catch (_: RuntimeException) { AdminAction.UNAVAILABLE }
    }

    /** A request is not completion; Android may remove the component asynchronously. */
    internal fun removeAdmin(context: Context): AdminAction {
        return try {
            val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return AdminAction.UNAVAILABLE
            if (!dpm.isAdminActive(admin(context))) {
                if (context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_DEVICE_ADMIN))
                    AdminAction.ALREADY_INACTIVE else AdminAction.UNAVAILABLE
            } else {
                dpm.removeActiveAdmin(admin(context))
                AdminAction.REMOVAL_REQUESTED
            }
        } catch (_: RuntimeException) { AdminAction.UNAVAILABLE }
    }

    fun isAccessibilityEnabled(context: Context): Boolean =
        protectionAccessibilityPermission(context) == ProtectionPermission.GRANTED

    internal fun protectionAccessibilityPermission(context: Context): ProtectionPermission =
        protectionAccessibilityEvidence(context).permission

    /** Settings selection is not service binding. Consider only our own exact component. */
    internal fun protectionAccessibilityEvidence(context: Context): AccessibilityGrantEvidence {
        val guard = ComponentName(context, GuardService::class.java)
        val selection = try {
            OwnAccessibilitySelection.parse(
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                guard.packageName, guard.className)
        } catch (_: RuntimeException) { ProtectionPermission.UNKNOWN }
        val listed = try {
            val manager = context.getSystemService(AccessibilityManager::class.java)
            val list = manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            if (list == null) null else if (list.any { service ->
                    val info = service.resolveInfo?.serviceInfo
                    info != null && info.packageName == guard.packageName && info.name == guard.className
                }) true else if (list.any { it.resolveInfo?.serviceInfo == null }) null else false
        } catch (_: RuntimeException) { null }
        return AccessibilityGrantEvidence(selection,listed)
    }

    fun openAccessibilitySettings(activity: Activity) = open(activity, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    fun openUsageSettings(activity: Activity) = open(activity, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    internal fun openAdminSettings(activity: Activity) = open(activity, Intent(Settings.ACTION_SECURITY_SETTINGS))
    private fun open(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent); true
    } catch (_: RuntimeException) { false }

    /** Only called from foreground user actions; widgets also receive Android's own update broadcasts. */
    fun updateSurfaces(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, FocusWidgetProvider::class.java))
        if (ids.isNotEmpty()) FocusWidgetProvider.show(app, manager, ids)
        // The shortcut has no changing timer or "on" indicator; a tile refresh is unnecessary.
    }

    internal fun focusIntent(context: Context) = Intent(context, MainActivity::class.java)
        .setAction("com.shaanguard.studyfocus.OPEN_FOCUS")
        .putExtra("tab", "focus")
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)

    internal fun focusPendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 126, focusIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}

/** Deliberately empty. In particular, no disable warning, re-enrollment or admin policies. */
class FocusAdminReceiver : DeviceAdminReceiver()

class FocusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        show(context, appWidgetManager, appWidgetIds)

    companion object {
        fun show(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val dark = FocusStore.get(context).prefs.getBoolean("dark", false)
            val skin = UiKit(context, dark)
            val (background, artwork) = when(skin.style) {
                "paper" -> (if(dark) R.drawable.widget_back_paper_night else R.drawable.widget_back_paper_day) to R.drawable.widget_plane
                "koi" -> (if(dark) R.drawable.widget_back_koi_night else R.drawable.widget_back_koi_day) to R.drawable.widget_fish
                "signal" -> (if(dark) R.drawable.widget_back_signal_night else R.drawable.widget_back_signal_day) to R.drawable.widget_wave
                "after" -> (if(dark) R.drawable.widget_back_after_night else R.drawable.widget_back_after_day) to R.drawable.widget_pixelcat
                "pop" -> (if(dark) R.drawable.widget_back_pop_night else R.drawable.widget_back_pop_day) to R.drawable.widget_popstar
                else -> (if(dark) R.drawable.widget_back_orbit_night else R.drawable.widget_back) to R.drawable.widget_seed
            }
            val views = RemoteViews(context.packageName, R.layout.focus_widget)
            // Standard RemoteViews API, only one update when a widget is added or a preference changes.
            // No dynamic timer, private subject/date, or periodic invalidation goes to the launcher.
            views.setInt(R.id.widget_open, "setBackgroundResource", background)
            views.setTextColor(R.id.widget_title_text,skin.skinHeroInk)
            views.setTextColor(R.id.widget_subtitle_text,if(skin.style=="orbit")skin.skinHeroAccent else skin.skinHeroMuted)
            views.setImageViewResource(R.id.widget_theme_art,artwork)
            views.setOnClickPendingIntent(R.id.widget_open, Platform.focusPendingIntent(context))
            for (id in ids) manager.updateAppWidget(id, views)
        }
    }
}

/** System-added shortcut, not an always-running foreground service or an automatic focus toggle. */
class FocusTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.tile_name)
            contentDescription = getString(R.string.widget_description)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        // No lock-screen bypass; unlock before exposing the personal timer UI.
        val launch = Runnable {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                startActivityAndCollapse(Platform.focusPendingIntent(this))
            else startActivityAndCollapse(Platform.focusIntent(this))
        }
        if (isLocked) unlockAndRun(launch) else launch.run()
    }
}
