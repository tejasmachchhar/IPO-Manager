package com.ipomanager.app.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ipomanager.app.IpoManagerApp
import com.ipomanager.app.data.local.AuditLogEntity
import com.ipomanager.app.data.local.LookupValueEntity
import com.ipomanager.app.data.prefs.AppPrefs
import com.ipomanager.app.data.repository.LedgerRepository
import com.ipomanager.app.data.repository.ValidationException
import com.ipomanager.app.domain.calc.*
import com.ipomanager.app.domain.model.LedgerSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class AppUiState(
    val active: LedgerSnapshot = LedgerSnapshot(),
    val archived: LedgerSnapshot = LedgerSnapshot(),
    val engine: FinancialEngine = FinancialEngine(LedgerSnapshot(), LocalDate.now()),
    val issues: List<ValidationIssue> = emptyList(),
    val prefs: AppPrefs = AppPrefs(),
    val lookups: Map<String, List<LookupValueEntity>> = emptyMap(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val loaded: Boolean = false,
) {
    fun lookupValues(key: String): List<String> =
        lookups[key].orEmpty().filter { it.isActive }.sortedBy { it.sortOrder }.map { it.value }
}

class MainViewModel(val container: com.ipomanager.app.platform.AppContainer) : ViewModel() {
    val repo: LedgerRepository get() = container.repository

    private val today = MutableStateFlow(LocalDate.now())
    private val generation = MutableStateFlow(0)

    fun refreshToday() {
        val now = LocalDate.now()
        if (today.value != now) today.value = now
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<AppUiState> = generation.flatMapLatest {
        val repository = container.repository
        val lookupsAndAudit = combine(
            repository.observeAllLookups(),
            repository.observeAudit(),
        ) { lookups, audit -> lookups to audit }
        combine(
            repository.observeSnapshot(),
            repository.observeArchivedSnapshot(),
            container.settings.prefs,
            lookupsAndAudit,
            today,
        ) { active, archived, prefs, (lookups, audit), currentDay ->
            val engine = FinancialEngine(active, currentDay)
            AppUiState(
                active = active,
                archived = archived,
                engine = engine,
                issues = ValidationEngine.validate(engine),
                prefs = prefs,
                lookups = lookups.groupBy { it.listKey },
                auditLogs = audit,
                today = currentDay,
                loaded = true,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(today = LocalDate.now()),
    )

    /** Snackbar / feedback messages from long-running actions. */
    val messages = MutableStateFlow<String?>(null)

    fun postMessage(message: String) {
        messages.value = message
    }

    fun consumeMessage() {
        messages.value = null
    }

    fun ValidationException.userMessage(): String = message ?: "Validation failed"

    /** Replace the live database with validated backup bytes and rebind all flows. */
    fun restoreBackup(bytes: ByteArray, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val safety = container.restoreDatabase(bytes)
                    container.repository.syncSequencesToData()
                    container.repository.logSystemEvent(
                        "RESTORE", "SYSTEM", "BACKUP",
                        mapOf("safety_copy" to safety.name),
                        "Backup restored from file (safety copy: ${safety.name})",
                    )
                }
            }
            if (result.isSuccess) generation.value += 1
            onResult(result)
        }
    }

    companion object {
        fun factory(app: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val container = (app as IpoManagerApp).container
                return MainViewModel(container) as T
            }
        }
    }
}
