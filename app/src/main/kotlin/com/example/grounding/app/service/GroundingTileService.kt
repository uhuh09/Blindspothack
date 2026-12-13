package com.example.grounding.app.service

import android.service.quicksettings.TileService

/** One-action manual start from Quick Settings (architecture spec §2, §15). */
class GroundingTileService : TileService() {
    override fun onClick(): Unit = TODO("Roadmap phase 1: dispatch ManualStart via the coordinator")
}
