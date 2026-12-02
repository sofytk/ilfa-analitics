package com.sonchasapps.ilfa_analitics.presentation.customers

import com.sonchasapps.ilfa_analitics.domain.analytics.PatientCategoryFilter
import com.sonchasapps.ilfa_analitics.domain.customers.PatientProfile
import com.sonchasapps.ilfa_analitics.domain.customers.PatientSummary
import com.sonchasapps.ilfa_analitics.domain.repository.CustomersRepository
import com.sonchasapps.ilfa_analitics.presentation.analytics.LoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CustomersViewModel(private val repo: CustomersRepository) {
    private val _list = MutableStateFlow<LoadState<List<PatientSummary>>>(LoadState.Initial)
    val list: StateFlow<LoadState<List<PatientSummary>>> = _list.asStateFlow()

    private val _sel = MutableStateFlow<Long?>(null)
    val selected: StateFlow<Long?> = _sel.asStateFlow()

    private val _profile = MutableStateFlow<LoadState<PatientProfile>>(LoadState.Initial)
    val profile: StateFlow<LoadState<PatientProfile>> = _profile.asStateFlow()

    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    private val _category = MutableStateFlow(PatientCategoryFilter.ALL)
    val category: StateFlow<PatientCategoryFilter> = _category.asStateFlow()

    suspend fun load() {
        _list.value = LoadState.Loading
        try {
            val l = repo.patients()
            _list.value = if (l.isEmpty()) LoadState.Empty("Нет клиентов") else LoadState.Loaded(l)
            if (_sel.value == null && l.isNotEmpty()) select(l.first().id)
        } catch (t: Throwable) {
            _list.value = LoadState.Error(t.message ?: "Ошибка загрузки")
        }
    }

    fun setSearch(q: String) {
        _search.value = q
    }

    fun setCategory(c: PatientCategoryFilter) {
        _category.value = c
    }

    suspend fun select(id: Long) {
        _sel.value = id
        _profile.value = LoadState.Loading
        try {
            _profile.value = LoadState.Loaded(repo.profile(id))
        } catch (t: Throwable) {
            _profile.value = LoadState.Error(t.message ?: "Ошибка загрузки")
        }
    }
}
