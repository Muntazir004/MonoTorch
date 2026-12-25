package com.monotorch.app;

import android.content.ComponentName;
import android.content.Context;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile, a backup way to reach the light from the lock screen. */
public class TorchTileService extends TileService {

    static void refresh(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, TorchTileService.class));
        } catch (RuntimeException ignored) {
            // The tile has not been added yet.
        }
    }

    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        TorchEngine.get(this).toggle(Prefs.SHORTCUT);
        update();
    }

    private void update() {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(TorchEngine.get(this).isOn() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
