# Модель данных SQLite (ER-диаграмма)

```mermaid
erDiagram
  PATIENT ||--o| PATIENT_IDENTITY : ""
    PATIENT ||--o{ VISIT : ""
    PATIENT ||--o{ PATIENT_SEGMENT : ""
    VISIT ||--o{ SERVICE_LINE : ""
    SERVICE ||--o{ SERVICE_LINE : ""
    VISIT ||--o{ VISIT_SERVICE : ""
    SERVICE ||--o{ VISIT_SERVICE : ""
    VISIT ||--o| VISIT_PROVENANCE : ""
    IMPORT_FILE ||--o{ VISIT_PROVENANCE : ""
    IMPORT_FILE ||--o{ IMPORT_ISSUE : ""
    STRATEGY ||--o| STRATEGY_APPROVAL : ""
    STRATEGY ||--o{ CAMPAIGN_DRAFT : ""

    PATIENT {
        INTEGER id PK
        TEXT surname
        TEXT name
        TEXT patronymic
        TEXT date_of_birth
        TEXT gender
        TEXT phone
        INTEGER phone_visible
        TEXT segment "устаревшее поле"
    }

    PATIENT_IDENTITY {
        INTEGER patient_id PK, FK
        TEXT normalized_full_name_key UK
        TEXT original_full_name
    }

    VISIT {
        INTEGER id PK
        INTEGER patient_id FK
        TEXT visit_date "ISO yyyy-MM-dd"
        TEXT visit_time "HH:mm"
        TEXT doctor
        REAL amount "RUB; NULL, если данные неполные"
    }

    SERVICE {
        INTEGER id PK
        TEXT name
        TEXT category
        REAL price
        REAL cost
    }

    VISIT_SERVICE {
        INTEGER visit_id PK, FK
        INTEGER service_id PK, FK
        REAL amount "устаревший агрегат; RUB"
        TEXT segment
    }

    SERVICE_LINE {
        INTEGER id PK
        INTEGER visit_id FK
        INTEGER service_id FK
        INTEGER source_row
        TEXT original_label
        TEXT normalized_label
        INTEGER quantity
        INTEGER unit_price_minor "копейки"
        INTEGER line_amount_minor "копейки"
        TEXT doctor
    }

    IMPORT_FILE {
        INTEGER id PK
        TEXT filename
        TEXT path_at_import
        TEXT sha256
        INTEGER size_bytes
        TEXT parser_version
        TEXT mapping_version
        TEXT status
        INTEGER discovered_at_epoch_ms
        INTEGER completed_at_epoch_ms
        INTEGER discovered_count
        INTEGER imported_count
        INTEGER rejected_count
        INTEGER warning_count
    }

    IMPORT_ISSUE {
        INTEGER id PK
        INTEGER import_file_id FK
        TEXT severity
        TEXT sheet_row
        TEXT field_name
        TEXT reason_code
        TEXT redacted_value
        TEXT message
    }

    VISIT_PROVENANCE {
        INTEGER visit_id PK, FK
        INTEGER import_file_id FK
        TEXT visit_reference
        TEXT sheet_name
        TEXT sheet_row_reference
        TEXT parser_version
        TEXT mapping_version
    }

    PATIENT_SEGMENT {
        INTEGER id PK
        INTEGER patient_id FK
        TEXT segment
        TEXT rule_version
        INTEGER evaluation_epoch_ms
        TEXT reason_codes
        TEXT supporting_metrics
        TEXT limitation
    }

    DOCTOR {
        INTEGER id PK
        TEXT name UK
    }

    SERVICE_CATALOG_ITEM {
        INTEGER id PK
        TEXT original_label
        TEXT normalized_label
        TEXT mapping_version
    }

    STRATEGY {
        INTEGER id PK
        TEXT strategy_key
        TEXT title
        TEXT subtitle
        TEXT rationale
        TEXT eligibility_rule
        INTEGER audience_size
        REAL evidence_conversion
        REAL baseline_rate
        REAL scenario_rate
        TEXT scenario_assumptions
        TEXT channel_guidance
        TEXT recommended_message
        TEXT exclusions
        INTEGER requires_approval
        INTEGER is_custom
        TEXT service_keyword
        INTEGER min_visits
        INTEGER min_recency_days
    }

    STRATEGY_APPROVAL {
        INTEGER strategy_id PK, FK
        INTEGER approved_at_epoch_ms
    }

    CAMPAIGN_DRAFT {
        INTEGER id PK
        INTEGER strategy_id FK
        TEXT rule_version
        INTEGER audience_snapshot_epoch_ms
        TEXT reason_codes
        TEXT copy_subject
        TEXT copy_message
        TEXT approval_state
        TEXT approved_by
        INTEGER approved_epoch_ms
        INTEGER exported_epoch_ms
    }

    APP_META {
        TEXT meta_key PK
        TEXT meta_value
        INTEGER updated_at_epoch_ms
    }
```

