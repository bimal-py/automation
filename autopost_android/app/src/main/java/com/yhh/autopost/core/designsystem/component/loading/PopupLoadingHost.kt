package com.yhh.autopost.core.designsystem.component.loading

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * hamropoints' `context.showPopupLoading(message)` / `hidePopupLoading()`.
 *
 * [PopupLoadingHost] wraps the whole app once (in AppView). Any screen can then
 * do `LocalPopupLoading.current.showPopupLoading(...)`, usually from a
 * LaunchedEffect that watches the ViewModel's state.
 */
@Stable
class PopupLoadingController {
    var data: PopupLoadingData? by mutableStateOf(null)
        private set

    fun showPopupLoading(message: String) = showPopupLoading(PopupLoadingData(message))

    fun showPopupLoading(data: PopupLoadingData) {
        this.data = data
    }

    fun hidePopupLoading() {
        data = null
    }
}

val LocalPopupLoading = staticCompositionLocalOf<PopupLoadingController> {
    error("PopupLoadingHost is missing above this screen")
}

@Composable
fun PopupLoadingHost(content: @Composable () -> Unit) {
    val controller = remember { PopupLoadingController() }
    CompositionLocalProvider(LocalPopupLoading provides controller) {
        Box {
            content()
            controller.data?.let { PopupLoadingCard(it) }
        }
    }
}
