package com.moremoney.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

internal enum class PickerPurpose { STATEMENT, BACKUP, RESTORE, CSV, RECEIPT }

internal data class LedgerPickerRequest(
    val purpose: PickerPurpose,
    val ledgerId: Long,
    val entryId: Long? = null,
    val copyEntry: Boolean = false,
    val refundEntry: Boolean = false
)

internal data class LedgerPickerResult(val request: LedgerPickerRequest, val uri: Uri)

internal class PickerMemory {
    var awaiting: LedgerPickerRequest? = null
    var result by mutableStateOf<LedgerPickerResult?>(null)
}

internal class LedgerSystemPickers(activity: ComponentActivity, private val memory: PickerMemory) {
    val result get() = memory.result

    private val open = activity.registerForActivityResult(LocalOpenDocument(), ::finish)
    private val backup = activity.registerForActivityResult(LocalCreateDocument("application/octet-stream"), ::finish)
    private val csv = activity.registerForActivityResult(LocalCreateDocument("text/csv"), ::finish)
    private val photo = activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia(), ::finish)

    fun launch(request: LedgerPickerRequest, filename: String = "") {
        if (memory.awaiting != null || result != null) return
        memory.awaiting = request
        try {
            when (request.purpose) {
                PickerPurpose.STATEMENT, PickerPurpose.RESTORE -> open.launch(arrayOf("*/*"))
                PickerPurpose.BACKUP -> backup.launch(filename)
                PickerPurpose.CSV -> csv.launch(filename)
                PickerPurpose.RECEIPT -> photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        } catch (failure: RuntimeException) {
            memory.awaiting = null
            throw failure
        }
    }

    fun consume(pending: LedgerPickerResult): Boolean {
        if (result !== pending) return false
        memory.result = null
        return true
    }

    private fun finish(uri: Uri?) {
        val request = memory.awaiting
        memory.awaiting = null
        if (uri != null && request != null) memory.result = LedgerPickerResult(request, uri)
    }
}

internal val LocalLedgerPickers = staticCompositionLocalOf<LedgerSystemPickers> {
    error("Ledger file pickers are unavailable")
}

private class LocalOpenDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

private class LocalCreateDocument(mime: String) : ActivityResultContracts.CreateDocument(mime) {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}
