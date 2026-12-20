package co.azad.bridge.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class DevOptionsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        DevOptionsHelper.ensureWirelessDebuggingEnabled(this)
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        DevOptionsHelper.toggle(this, showToast = true)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val enabled = DevOptionsHelper.isDevOptionsEnabled(this)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Dev Options"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) "ON" else "OFF"
        }
        tile.updateTile()
    }
}
