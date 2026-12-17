package pe.lee.feature.sharecard.studio

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal class ExportTask : ViewModel() {
    var snapshot: Sequence? = null
    var active by mutableStateOf(false)
        private set
    var status by mutableStateOf("")
        private set
    private var job: Job? = null

    fun start(context: Context, uri: Uri, error: String) {
        val plan = snapshot ?: return
        if (active) return
        active = true
        status = "0%"
        job = viewModelScope.launch {
            try {
                val result = runCatching { writeDesign(context, plan, uri) { status = "$it%" } }
                ensureActive()
                status = if (result.isSuccess) "✓" else error
            } finally {
                active = false
            }
        }
    }

    fun cancel() {
        job?.cancel()
        status = ""
    }
}
