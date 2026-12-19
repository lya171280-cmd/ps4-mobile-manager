package com.ps4mobile.manager.transfer

sealed interface TransferState {
    data object Queued : TransferState
    data class Running(val bytes: Long, val total: Long?) : TransferState
    data object Cancelled : TransferState
    data object Completed : TransferState
    data class Failed(val code: String) : TransferState
}

interface TransferScheduler {
    suspend fun cancel(id: String)
}
