package com.moremoney.app.platform

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.moremoney.app.MainActivity
import com.moremoney.app.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class QuickAddTileService : TileService() {
    private val scope = MainScope()
    private var labelUpdate: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        labelUpdate?.cancel()
        labelUpdate = scope.launch {
            val strings = localizedPlatformContext(readPlatformLanguage(this@QuickAddTileService))
            qsTile?.apply {
                label = strings.getString(R.string.platform_quick_add)
                state = Tile.STATE_ACTIVE
                updateTile()
            }
        }
    }

    override fun onStopListening() {
        labelUpdate?.cancel()
        labelUpdate = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::openQuickAdd) else openQuickAdd()
    }

    @Suppress("DEPRECATION")
    private fun openQuickAdd() {
        val intent = intent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            val activity = PendingIntent.getActivity(this, 201, intent, PendingIntent.FLAG_IMMUTABLE)
            if (activity != null) startActivityAndCollapse(activity)
        } else {
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        const val ACTION_QUICK_ADD = "com.moremoney.app.action.QUICK_ADD"

        fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_QUICK_ADD)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
