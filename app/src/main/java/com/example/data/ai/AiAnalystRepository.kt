package com.example.data.ai

import com.example.data.model.AiAnalysisResult
import com.example.data.model.CopilotMessage
import com.example.data.model.OsintScanResult
import kotlinx.coroutines.flow.Flow

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Success(val analysis: AiAnalysisResult) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

interface AiAnalystRepository {
    fun analyzeScanStream(scan: OsintScanResult): Flow<AiStreamState>
    fun askCopilotStream(
        scan: OsintScanResult,
        history: List<CopilotMessage>,
        question: String
    ): Flow<String>
}
