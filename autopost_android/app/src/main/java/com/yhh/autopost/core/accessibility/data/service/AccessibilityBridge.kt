package com.yhh.autopost.core.accessibility.data.service

import com.yhh.autopost.core.error.PermissionException
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android creates the accessibility service, not us, so nothing can inject it.
 * The service registers itself here when it starts; everyone else asks the
 * bridge for the [UiDriver].
 */
@Singleton
class AccessibilityBridge @Inject constructor() {
    @Volatile private var service: AutoPostAccessibilityService? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    internal fun attach(s: AutoPostAccessibilityService) {
        service = s
        _connected.value = true
    }

    internal fun detach(s: AutoPostAccessibilityService) {
        if (service === s) {
            service = null
            _connected.value = false
        }
    }

    fun driverOrNull(): UiDriver? = service?.driver

    fun requireDriver(): UiDriver = driverOrNull() ?: throw PermissionException(
        "The accessibility service is off. Open Setup and switch on 'AutoPost poster'.",
    )
}
