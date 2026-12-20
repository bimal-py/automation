package com.yhh.autopost.core.accessibility.data.repository.local

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.yhh.autopost.core.accessibility.data.service.AccessibilityBridge
import com.yhh.autopost.core.accessibility.data.service.AutoPostAccessibilityService
import com.yhh.autopost.core.accessibility.domain.entity.AccessibilityStatusEntity
import com.yhh.autopost.core.accessibility.domain.repository.AccessibilityRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccessibilityRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bridge: AccessibilityBridge,
) : AccessibilityRepository {

    override fun status() = AccessibilityStatusEntity(
        enabledInSettings = enabledInSettings(),
        connected = bridge.connected.value,
    )

    override fun watchStatus(): Flow<AccessibilityStatusEntity> = bridge.connected.map { status() }

    private fun enabledInSettings(): Boolean {
        val ours = ComponentName(context, AutoPostAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
    }
}
