package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class WatchedTarget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayTarget: String = "",
    val targetType: String = TargetType.DOMAIN.name,
    val lastScanId: String = "",
    val lastExposureScore: Long = 0L,
    val lastSubdomainCount: Long = 0L,
    val lastMissingHeadersCount: Long = 0L,
    val lastRepoCount: Long = 0L,
    val lastCheckedEpochMs: Long = 0L,
    val checkIntervalHours: Long = 24L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedTargetType(): TargetType =
        enumValues<TargetType>().firstOrNull { it.name == targetType } ?: TargetType.DOMAIN
}

@Keep
@IgnoreExtraProperties
data class ChangeAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetDisplay: String = "",
    val title: String = "",
    val details: String = "",
    val severity: String = RiskLevel.INFO.name,
    val scoreDelta: Long = 0L,
    val readStatus: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSeverity(): RiskLevel =
        enumValues<RiskLevel>().firstOrNull { it.name == severity } ?: RiskLevel.INFO
}

data class CopilotMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)
