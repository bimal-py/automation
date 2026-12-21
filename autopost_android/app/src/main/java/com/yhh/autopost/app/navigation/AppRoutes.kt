package com.yhh.autopost.app.navigation

/** Route names (hamropoints keeps these next to its go_router config). */
object AppRoutes {
    // The three tabs in the bottom bar.
    const val POST = "post"
    const val HISTORY = "history"
    const val SETUP = "setup"

    // Opened on top of a tab (no bottom bar).
    const val ARG_RUN_ID = "id"
    const val RUN_DETAIL = "history/{$ARG_RUN_ID}"

    fun runDetail(id: String): String = "history/$id"

    /** Routes that show the bottom bar. */
    val TABS = setOf(POST, HISTORY, SETUP)
}
