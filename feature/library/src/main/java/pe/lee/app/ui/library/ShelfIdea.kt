package pe.lee.app.ui.library

import pe.lee.feature.library.R

internal enum class ShelfIdea(val label: Int) {
    PAUSED(R.string.discover_paused),
    FAVORITE(R.string.discover_fav),
    RELATED(R.string.discover_near),
    WAITING(R.string.discover_old),
    MISSING(R.string.discover_offline),
    READY(R.string.discover_ready),
    LOOSE(R.string.discover_loose),
    AGAIN(R.string.discover_again),
    DAILY(R.string.discover_surprise),
}
