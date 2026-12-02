package com.sonchasapps.ilfa_analitics.domain.repository

import com.sonchasapps.ilfa_analitics.domain.model.CampaignDraft
import com.sonchasapps.ilfa_analitics.domain.model.ImportFile
import com.sonchasapps.ilfa_analitics.domain.model.ImportIssue
import com.sonchasapps.ilfa_analitics.domain.model.PatientSegment
import com.sonchasapps.ilfa_analitics.domain.model.ServiceLine
import com.sonchasapps.ilfa_analitics.domain.model.Visit

interface ImportRepository {
    suspend fun findSuccessfulHash(hash: String, parserVersion: String, mappingVersion: String): ImportFile?
    suspend fun saveFile(importFile: ImportFile, issues: List<ImportIssue>)
}

interface VisitRepository {
    suspend fun upsertVisitWithServices(visit: Visit, services: List<ServiceLine>)
}

interface SegmentationRepository {
    suspend fun saveAssignments(assignments: List<PatientSegment>)
}

interface CampaignDraftRepository {
    suspend fun saveDraft(draft: CampaignDraft)
    suspend fun approveDraft(id: Long, approvedBy: String, epochMs: Long): Boolean
    suspend fun recordExport(id: Long, epochMs: Long): Boolean
}
