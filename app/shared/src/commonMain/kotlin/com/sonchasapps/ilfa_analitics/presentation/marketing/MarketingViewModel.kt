package com.sonchasapps.ilfa_analitics.presentation.marketing

import com.sonchasapps.ilfa_analitics.domain.marketing.CustomStrategyInput
import com.sonchasapps.ilfa_analitics.domain.marketing.StrategyDetail
import com.sonchasapps.ilfa_analitics.domain.marketing.StrategySummary
import com.sonchasapps.ilfa_analitics.domain.repository.MarketingRepository
import com.sonchasapps.ilfa_analitics.presentation.analytics.LoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MarketingViewModel(private val repo: MarketingRepository) {
    private val _list = MutableStateFlow<LoadState<List<StrategySummary>>>(LoadState.Initial)
    val list: StateFlow<LoadState<List<StrategySummary>>> = _list.asStateFlow()

    private val _sel = MutableStateFlow<Long?>(null)
    val selected: StateFlow<Long?> = _sel.asStateFlow()

    private val _detail = MutableStateFlow<LoadState<StrategyDetail>>(LoadState.Initial)
    val detail: StateFlow<LoadState<StrategyDetail>> = _detail.asStateFlow()

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    suspend fun load(preferredKey: String? = null) {
        _list.value = LoadState.Loading
        try {
            val l = repo.strategies()
            _list.value = if (l.isEmpty()) LoadState.Empty("Нет стратегий") else LoadState.Loaded(l)
            val targetId = preferredKey?.let { key -> l.firstOrNull { it.strategyKey == key }?.id }
                ?: _sel.value?.takeIf { cur -> l.any { it.id == cur } }
                ?: l.firstOrNull()?.id
            if (targetId != null) select(targetId)
        } catch (t: Throwable) {
            _list.value = LoadState.Error(t.message ?: "Ошибка загрузки")
        }
    }

    suspend fun select(id: Long) {
        _sel.value = id
        _detail.value = LoadState.Loading
        try {
            val d = repo.detail(id)
            _detail.value = LoadState.Loaded(d)
            _draft.value = d.recommendedMessage
        } catch (t: Throwable) {
            _detail.value = LoadState.Error(t.message ?: "Ошибка загрузки")
        }
    }

    suspend fun selectByKey(strategyKey: String) {
        val currentList = (_list.value as? LoadState.Loaded)?.value ?: repo.strategies()
        val match = currentList.firstOrNull { it.strategyKey == strategyKey } ?: return
        select(match.id)
    }

    fun setDraft(v: String) {
        _draft.value = v
    }

    suspend fun saveDraft(id: Long) {
        repo.saveDraft(id, _draft.value)
        select(id)
    }

    suspend fun approve(id: Long) {
        repo.saveDraft(id, _draft.value)
        repo.approve(id)
        select(id)
    }

    suspend fun previewCustomAudience(serviceKeyword: String?, minVisits: Int, minRecencyDays: Int): Int =
        repo.previewAudienceSize(serviceKeyword, minVisits, minRecencyDays)

    suspend fun createCustom(input: CustomStrategyInput) {
        val newId = repo.createCustomStrategy(input)
        load()
        select(newId)
    }

    suspend fun exportCsv(id: Long): String = repo.exportApprovedCampaignCsv(id)
}
