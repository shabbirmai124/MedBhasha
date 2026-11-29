# MedBhasha (মেডভাষা) — System Architecture & Clinical Safety Blueprint

## 1. Regulatory & Clinical Safety Boundary (Bangladesh Drug & Cosmetics Act 2023)

MedBhasha is strictly engineered as a **read-only health-literacy and medication-adherence bridge** (non-SaMD):
1. **No Diagnosis or Treatment Advice:** Never interprets lab ranges diagnostically, never suggests alternative drugs, and never instructs patients to stop prescribed medicines.
2. **Zero LLM Pharmacology Guessing:** Gemini (`gemini-2.5-flash`) is restricted strictly to optical transcription (`responseMimeType = "application/json"`, `responseSchema`). All brand-to-generic resolution, combination-salt expansion, duplicate ingredient checks, and DDInter interaction lookups execute deterministically in Kotlin + SQLDelight (`medbhasha_v1.db`).
3. **Mandatory Confidence Gatekeeper (`0.85`) & LASA Margin (`0.10`):** Any item with `visionConfidence < 0.85` OR look-alike/sound-alike ambiguity across distinct generic salts is blocked from auto-scheduling and routed to **Pharmacist Confirmation**.
4. **First-Launch Bilingual Consent:** Displays and speaks the explicit Bangla + English non-diagnostic disclaimer on first launch.

## 2. Hybrid Neuro-Symbolic Architecture

```mermaid
flowchart TD
    UI["Compose Multiplatform UI\n(Android + Desktop JVM)\nBilingual: বাংলা + English"] --> Quality["ImageQualityAnalyzer\n(Laplacian Blur + Foil Glare Check)"]
    Quality -- Rejected --> VoiceWarn["Bangla/English Voice Prompt\nRetake with Tilt / Good Light"]
    Quality -- Acceptable --> Gateway["Ktor API Gateway (:server)\nRate Limiter + GOOGLE_API_KEY"]
    Gateway --> Gemini["Gemini 2.5 Flash\n(google-genai-kotlin)\nStrict responseSchema JSON"]
    Gemini --> Resolver["FuzzyDrugResolver (:shared)\nJaro-Winkler + Levenshtein + Strength/Form"]
    Resolver --> LocalDB[("SQLDelight Offline DB\nmedbhasha_v1.db\n17k+ BD Brands + 36k+ DDInter")]
    Resolver -- "confidence < 0.85 or LASA collision" --> PharmGate["Pharmacist Confirmation Card\n(Auto-Schedule Blocked)"]
    Resolver -- Verified --> Safety["InteractionChecker (:shared)\nDuplicate Active Salts + Class Overlap + DDInter"]
    Safety --> Pillbox["Offline Pillbox (active_schedule)\nAndroid AlarmManager + bn-BD TTS"]
```

## 3. Prescription vs. Pharmacy Strip Reconciliation Flow

```mermaid
sequenceDiagram
    participant Patient as Patient / রোগী
    participant App as MedBhasha App
    participant Gateway as Ktor + Gemini 2.5 Flash
    participant DB as SQLDelight (medbhasha_v1.db)

    Patient->>App: Captures Prescription & Pharmacy Strip
    App->>App: Local Blur & Foil Glare Pre-Check
    App->>Gateway: Compressed JPEG (max 1280px) -> /api/v1/extract
    Gateway-->>App: Strict @Serializable PrescriptionExtractionResult
    App->>DB: Resolve Brand -> Generic Components + Strength
    alt Generic Salt & Strength Match
        App-->>Patient: Green Match + Spoken Bangla/English Confirmation
    else Generic Mismatch or Strength Mismatch
        App-->>Patient: Full-Screen Red Alert + Spoken Pharmacist Warning
    end
```

## 4. Module Structure

- `:shared` — Kotlin Multiplatform core (`android` + `jvm("desktop")`) with Clean Architecture layers (`domain`, `verification`, `data`, `voice`, `presentation`) and SQLDelight (`MedDatabase.sq`).
- `:androidApp` — Android client (`CameraX`, `AndroidBanglaVoiceSpeaker` using `bn-BD`/`en-US` TTS, `AlarmManager.setExactAndAllowWhileIdle`, offline SQLite asset bootstrap).
- `:desktopApp` — Compose Desktop JVM app for testing prescriptions & offline DB lookup on Windows/macOS/Linux.
- `:server` — Ktor Netty API gateway using `com.google.genai:google-genai-kotlin:2.3.0` (`POST /api/v1/extract`, `POST /api/v1/caregiver/alert`, `GET /health`).
- `:db-compiler` — Pure Kotlin dataset pipeline merging Bangladesh `medicine.db` + DDInter 2.0 CSVs into `medbhasha_v1.db`.
- `:benchmark` — Pure Kotlin evaluation suite running against `RxHandBD` and `Mendeley BD Prescriptions`.
