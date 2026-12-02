package com.sonchasapps.ilfa_analitics.presentation.analytics

import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsPeriod
import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsSnapshot
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalytics
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientCategoryFilter
import com.sonchasapps.ilfa_analitics.domain.analytics.ServiceSummary
import com.sonchasapps.ilfa_analitics.domain.repository.AnalyticsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface LoadState<out T> {
    data object Initial : LoadState<Nothing>
    data object Loading : LoadState<Nothing>
    data class Empty(val reason: String) : LoadState<Nothing>
    data class Error(val message: String) : LoadState<Nothing>
    data class Loaded<T>(val value: T) : LoadState<T>
}

class AnalyticsViewModel(private val repo: AnalyticsRepository) {
    private val _services = MutableStateFlow<LoadState<List<ServiceSummary>>>(LoadState.Initial)
    val services: StateFlow<LoadState<List<ServiceSummary>>> = _services.asStateFlow()

    private val _selected = MutableStateFlow<Long?>(null)
    val selected: StateFlow<Long?> = _selected.asStateFlow()

    private val _snapshot = MutableStateFlow<LoadState<AnalyticsSnapshot>>(LoadState.Initial)
    val snapshot: StateFlow<LoadState<AnalyticsSnapshot>> = _snapshot.asStateFlow()

    private val _clinic = MutableStateFlow<LoadState<ClinicAnalytics>>(LoadState.Initial)
    val clinic: StateFlow<LoadState<ClinicAnalytics>> = _clinic.asStateFlow()

    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    private val _period = MutableStateFlow(AnalyticsPeriod.ALL)
    val period: StateFlow<AnalyticsPeriod> = _period.asStateFlow()

    private val _category = MutableStateFlow(PatientCategoryFilter.ALL)
    val category: StateFlow<PatientCategoryFilter> = _category.asStateFlow()

    suspend fun load() {
        _services.value = LoadState.Loading
        _clinic.value = LoadState.Loading
        try {
            val list = repo.services()
            _services.value = if (list.isEmpty()) LoadState.Empty("Нет услуг в базе") else LoadState.Loaded(list)
            _clinic.value = LoadState.Loaded(repo.clinicAnalytics(_period.value, _category.value))
            val activeId = _selected.value ?: list.firstOrNull()?.id
            if (activeId != null) {
                select(activeId)
            } else {
                _snapshot.value = LoadState.Empty("Выберите услугу после импорта данных")
            }
        } catch (t: Throwable) {
            _services.value = LoadState.Error(t.message ?: "Ошибка загрузки")
            _clinic.value = LoadState.Error(t.message ?: "Ошибка загрузки аналитики")
        }
    }

    fun setSearch(q: String) {
        _search.value = q
    }

    suspend fun setPeriod(newPeriod: AnalyticsPeriod) {
        if (_period.value == newPeriod) return
        _period.value = newPeriod
        _clinic.value = LoadState.Loading
        try {
            _clinic.value = LoadState.Loaded(repo.clinicAnalytics(newPeriod, _category.value))
            _selected.value?.let { select(it) }
        } catch (t: Throwable) {
            _clinic.value = LoadState.Error(t.message ?: "Ошибка загрузки аналитики")
        }
    }

    suspend fun setCategory(newCategory: PatientCategoryFilter) {
        if (_category.value == newCategory) return
        _category.value = newCategory
        _clinic.value = LoadState.Loading
        try {
            _clinic.value = LoadState.Loaded(repo.clinicAnalytics(_period.value, newCategory))
        } catch (t: Throwable) {
            _clinic.value = LoadState.Error(t.message ?: "Ошибка загрузки аналитики")
        }
    }

    suspend fun select(id: Long) {
        _selected.value = id
        _snapshot.value = LoadState.Loading
        try {
            _snapshot.value = LoadState.Loaded(repo.snapshot(id, _period.value))
        } catch (t: Throwable) {
            _snapshot.value = LoadState.Error(t.message ?: "Ошибка загрузки")
        }
    }
}
