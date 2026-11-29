# MedBhasha (মেডভাষা)

**Offline-First Bangladeshi Prescription, Foil Strip & Medication Safety Translator for Android**

[![Platform](https://img.shields.io/badge/Platform-Android%20API%2024%2B-005A4E?style=flat-square&logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-005A4E?style=flat-square&logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20WCAG%20AAA-116B3A?style=flat-square)](app/src/main/kotlin/com/medbhasha/android/ui/theme/Theme.kt)
[![Safety Engine](https://img.shields.io/badge/Safety%20Engine-Deterministic%20SQLite%20%2B%20DDInter-8A4B08?style=flat-square)](app/src/main/kotlin/com/medbhasha/android/verification/MedBhashaCoordinator.kt)
[![Tests](https://img.shields.io/badge/Clinical%20Safety%20Tests-8%2F8%20Passing-116B3A?style=flat-square)](app/src/test/kotlin/com/medbhasha/android/SafetyEngineTest.kt)

![MedBhasha Hero Showcase — Clinical Prescription, Foil Strip & Voice Safety Translator](docs/images/01_hero_banner.jpg)

> **MedBhasha (মেডভাষা)** helps Bangladeshi patients, family caregivers, and elderly users read handwritten prescriptions, verify pharmacy foil strips against prescribed generic salts, detect duplicate active ingredients and major drug-drug interactions deterministically offline, and hear clear dosage instructions in natural Bangla (`bn-BD`).

---

## Table of Contents

1. [Clinical Mission & Why MedBhasha Exists](#1-clinical-mission--why-medbhasha-exists)
2. [End-to-End Deterministic Safety Architecture](#2-end-to-end-deterministic-safety-architecture)
3. [Handwritten Prescription Scanner](#3-handwritten-prescription-scanner)
4. [Pharmacy Foil Strip Reconciliation](#4-pharmacy-foil-strip-reconciliation)
5. [0.85 Confidence Gatekeeper & LASA Collision Guard](#5-085-confidence-gatekeeper--lasa-collision-guard)
6. [Local SQLite DDInter & Duplicate Salt Shield](#6-local-sqlite-ddinter--duplicate-salt-shield)
7. [Offline Pillbox & Daily Medication Alarm Schedule](#7-offline-pillbox--daily-medication-alarm-schedule)
8. [Bangla Voice Guidance (`bn-BD`) for Elderly Patients](#8-bangla-voice-guidance-bn-bd-for-elderly-patients)
9. [WCAG AAA High-Contrast Clinical Design System](#9-wcag-aaa-high-contrast-clinical-design-system)
10. [Offline Bangladeshi Medicine Catalog](#10-offline-bangladeshi-medicine-catalog)
11. [Tech Stack & Project Structure](#11-tech-stack--project-structure)
12. [Build, Testing & Verification](#12-build-testing--verification)
13. [Clinical Safety Disclaimer](#13-clinical-safety-disclaimer)

---

## 1. Clinical Mission & Why MedBhasha Exists

In Bangladesh, outpatient prescriptions are frequently handwritten using English brand shorthand (`1+0+1`, `0+0+1`, `ac`, `pc`, `SOS`), while local pharmacies may dispense equivalent generics or inadvertently substitute **Look-Alike / Sound-Alike (LASA)** brands. Elderly patients—many dealing with cataracts, low vision, or limited English literacy—face three recurring medication risks:

- **Illegible brand shorthand:** Misreading a single handwritten character can confuse a gastric drug (`Losec` / Omeprazole) with a potent loop diuretic (`Lasix` / Furosemide).
- **Hidden duplicate active ingredients:** Taking two different local brands containing the same generic salt (such as `Napa` + `Ace`, both containing Paracetamol) causes accidental overdose.
- **Wrong foil strip dispensed:** Opening a blister pack at home without verifying that the dispensed strip matches the doctor's prescribed generic ingredient and strength.

MedBhasha addresses these hazards with **zero diagnostic LLM hallucinations**: cloud vision AI performs **only** structured optical transcription, while every brand lookup, LASA collision check, duplicate salt alert, and drug-drug interaction runs **100% deterministically on-device** against a local SQLite pharmacology database.

---

## 2. End-to-End Deterministic Safety Architecture

![MedBhasha End-to-End Deterministic Clinical Safety Pipeline](docs/images/02_system_architecture.jpg)

### Architectural Separation of Responsibilities

| Pipeline Stage | Component | Responsibility | Runs Offline? |
| :--- | :--- | :--- | :---: |
| **1. Optical Capture & Blur Gate** | `CameraCaptureDialog.kt` + `ImageQualityAnalyzer.kt` | Captures prescription or blister strip via CameraX (`1.6.2`) or Android Photo Picker, validating image sharpness (Laplacian variance) and brightness before upload. | Yes |
| **2. Structured OCR Extraction** | `GeminiVisionExtractor.kt` + `AppCheckSetup.kt` | Calls Firebase AI Logic (`Firebase.ai`) protected by App Check to transcribe brand text, strength, frequency (`1+0+1`), meal timing, and raw `visionConfidence` into strict JSON (`Schema.obj`). **Never diagnoses or suggests alternatives.** | Cloud OCR |
| **3. Local Deterministic Resolver** | `MedBhashaDatabase.kt` + `FuzzyDrugResolver.kt` | Resolves extracted strings against `medbhasha_v1.db` (~100 Bangladeshi brands, 40+ generics/combos) using normalized Levenshtein + phonetic skeleton scoring. | **Yes** |
| **4. Safety Gatekeeper & DDInter** | `MedBhashaCoordinator.kt` + `InteractionChecker.kt` | Enforces the `0.85` confidence floor, `0.10` LASA ambiguity margin, duplicate generic detection, and deterministic DDInter pair checks. | **Yes** |
| **5. Bangla Voice & Pillbox Alarms** | `BanglaVoiceEngine.kt` + `PillAlarmScheduler.kt` | Converts verified schedules into warm, elderly-friendly `bn-BD` speech and exact local daily reminders. | **Yes** |

### Non-Negotiable Engineering Rules

1. **Zero LLM Clinical Judgment:** The Gemini model is constrained by a strict JSON schema (`responseMimeType = "application/json"`) solely for optical text transcription.
2. **Zero Client-Side API Keys:** No hardcoded Gemini API key exists anywhere in the APK; requests flow exclusively through Firebase AI Logic with Firebase App Check initialized before `setContent`.
3. **Fail-Safe Default:** Any uncertain, blurry, or colliding extraction halts automatic scheduling and routes the patient to a pharmacist confirmation prompt.

---

## 3. Handwritten Prescription Scanner

<p align="center">
  <img src="docs/images/03_prescription_scan_ui.jpg" alt="MedBhasha Prescription Scanner Screen — WCAG AAA High-Contrast UI" width="360" />
</p>

### How Prescription Scanning Works

- **Informed Consent First:** On initial scan, MedBhasha presents a clear Bangla disclosure explaining that only the prescription photograph is transmitted for OCR transcription while all medication schedules and drug checks stay on-device.
- **Pre-Flight Image Quality Check (`ImageQualityAnalyzer`):** Rejects severely blurred, dark, or overexposed captures immediately with actionable Bangla retake guidance so low-quality images never generate false transcriptions.
- **Structured Extraction & Verification:** Every parsed line item is immediately resolved locally into:
  - **Brand Name & Strength** (e.g., `Napa Extend 665 mg`, `Seclo 20 mg`)
  - **Generic Active Salt** (e.g., `Paracetamol`, `Omeprazole`)
  - **Parsed Daily Regimen** (`সকাল / দুপুর / রাত` badges with `খাওয়ার আগে` / `খাওয়ার পরে` meal timing)
  - **Verification Status Pill** (`নিরাপদ ও নিশ্চিত` Verified Safe, `ফার্মাসিস্টকে দেখান` Pharmacist Confirm, or `সতর্কতা` Critical Alert)
- **One-Tap Bangla Voice Summary:** A full-width `64dp` `PrimaryVoiceButton` reads the entire verified regimen aloud with haptic confirmation.

---

## 4. Pharmacy Foil Strip Reconciliation

<p align="center">
  <img src="docs/images/04_strip_reconcile_ui.jpg" alt="MedBhasha Pharmacy Foil Strip Reconciliation Screen — Safe Match and Critical Mismatch Alerts" width="360" />
</p>

### Closing the Gap Between Doctor & Pharmacy

Even when a prescription is read accurately, dispensing errors happen at the pharmacy counter or when multiple family members store blister strips together. The **Foil Strip Reconciliation** workflow (`StripReconcileScreen.kt`) lets patients scan the back of any medicine blister foil and deterministically compare it against their active prescription:

| Reconciliation Outcome | Visual Badge (WCAG AAA) | Clinical Meaning |
| :--- | :--- | :--- |
| **Verified Safe Match** | Forest Green (`#116B3A` on `#E6F4EC`, **8.4:1**) | The foil strip matches both the prescribed generic salt and dosage strength (including safe same-salt brand equivalents when confirmed). |
| **Strength / Brand Review** | Amber-Bronze (`#8A4B08` on `#FEF3C7`, **7.6:1**) | Same active salt detected with different strength or low OCR confidence — patient is advised to verify tablet splitting or dosage with a pharmacist. |
| **Critical Mismatch Alert** | Crimson (`#B42318` on `#FEE4E2`, **7.8:1**) | Wrong generic active ingredient or duplicate salt detected — stops the patient immediately with a high-visibility banner and spoken Bangla warning. |

---

## 5. 0.85 Confidence Gatekeeper & LASA Collision Guard

![MedBhasha 0.85 Confidence Threshold and LASA Collision Gatekeeper Flow](docs/images/05_lasa_confidence_gate.jpg)

### Deterministic Protection Against Look-Alike / Sound-Alike (LASA) Errors

Handwritten prescriptions frequently contain single-letter ambiguities that carry life-threatening clinical consequences. `FuzzyDrugResolver.kt` and `MedBhashaCoordinator.kt` enforce a dual-layer safety gate:

1. **Vision Confidence Floor (`< 0.85`):**
   If OCR reports `visionConfidence < 0.85`, the item is **never auto-scheduled** into the pillbox. It is tagged `RequirePharmacistConfirm`.
2. **LASA Similarity & Phonetic Collision Guard (`margin < 0.10` or phonetic similarity `>= 0.82` across distinct generics):**
   - Example: Handwritten **`Losek`** sits dangerously close to both **`Losec`** (*Omeprazole — PPI for gastric acid*) and **`Lasix`** (*Furosemide — loop diuretic for blood pressure/edema*).
   - Because the two candidates map to **different `genericId` entries** within the LASA margin (`< 0.10`) and share a colliding `phoneticSkeleton()`, MedBhasha blocks auto-confirmation and surfaces the mandatory Bangla warning:
     > *"এই ওষুধের নামটি অস্পষ্ট, দয়া করে ফার্মাসিস্টকে দেখিয়ে নিশ্চিত হন"*
3. **Strength-Aware Disambiguation:**
   When a benign spelling typo includes an explicit matching dosage strength (such as `Npa Ext 665mg` -> `Napa Extend 665 mg` vs `Napa Extra 500mg+65mg`), deterministic strength disambiguation safely resolves the exact intended medicine without false friction.

---

## 6. Local SQLite DDInter & Duplicate Salt Shield

![MedBhasha Local SQLite DDInter Drug Interaction and Duplicate Paracetamol Shield](docs/images/06_ddinter_interaction_shield.jpg)

### Zero-Latency, Zero-Hallucination Pharmacology Engine

All drug safety intelligence is stored locally inside **`medbhasha_v1.db`** (`MedBhashaDatabase.kt` + `BanglaPharmacologySeed.kt`) and evaluated by `InteractionChecker.kt`:

- **Duplicate Active Ingredient Detection:**
  Automatically flags when two different commercial Bangladeshi brands share the same active generic ingredient—even inside multi-ingredient combinations:
  - Example: **`Napa`** (`Paracetamol`) + **`Ace`** (`Paracetamol`) -> Immediate Crimson Duplicate Salt Alert preventing liver toxicity.
  - Example: **`Seclo`** (`Omeprazole`) + **`Losec`** (`Omeprazole`) -> Immediate Duplicate PPI Alert.
- **Deterministic DDInter Pair Checking (23+ Curated Clinical Rules):**
  Evaluates every unique pair of active generic salts across the patient's active prescription and saved pillbox:
  - **Major / Contraindicated Conflicts:** e.g., `Warfarin + Aspirin/NSAIDs` (severe bleeding risk), `Aspirin + Clopidogrel` (dual antiplatelet bleeding warning), `Metformin + Contrast/Alcohol`, `ACE Inhibitor + Potassium-sparing Diuretic` (`Ramipril + Spironolactone`), `Ciprofloxacin + Tizanidine`, `Amlodipine + Simvastatin`.
  - **Plain-Language Bangla Alerts:** Every triggered rule maps to verified, human-readable Bangla clinical guidance explaining *why* the combination requires doctor/pharmacist review before taking.

---

## 7. Offline Pillbox & Daily Medication Alarm Schedule

<p align="center">
  <img src="docs/images/07_offline_pillbox_ui.jpg" alt="MedBhasha Offline Pillbox and Daily Alarm Schedule UI" width="360" />
</p>

### Built for Reliability Without Internet Connectivity

Once prescriptions are verified, patients rarely have constant mobile data at home. `OfflinePillboxScreen.kt` and `PillAlarmScheduler.kt` work **100% offline**:

- **Time-of-Day Visual Anchoring (`DosageTimeBadge`):**
  Every medication displays unmistakable visual time slots with `48dp+` touch targets:
  - **Morning (`সকাল`)** — Warm sunrise icon (`08:00 AM`)
  - **Noon (`দুপুর`)** — Midday sun icon (`01:30 PM`)
  - **Night (`রাত`)** — Crescent moon icon (`09:00 PM`)
- **Explicit Meal Timing Tags:** Clear Bangla chips distinguish **Before Meal (`খাওয়ার আগে`)** from **After Meal (`খাওয়ার পরে`)**—critical for PPIs (`Omeprazole` / `Esomeprazole`), diabetes medications (`Metformin`), and NSAIDs.
- **Persistent Local Reminders:** Verified medicines save directly to `medbhasha_v1.db` and schedule Android `AlarmManager` notifications so patients never miss a dose even when offline or after device restart.
- **Safety Gate Enforcement:** Unconfirmed LASA or low-confidence entries are strictly excluded from automatic alarm scheduling until explicitly reviewed.

---

## 8. Bangla Voice Guidance (`bn-BD`) for Elderly Patients

![Elderly Patient Listening to MedBhasha Bangla Voice Medication Guidance](docs/images/08_bangla_voice_guidance.jpg)

### Accessible Audio-First Experience (`BanglaVoiceEngine.kt`)

For older adults with cataracts, diabetic retinopathy, or low reading fluency, visual text alone is never enough. MedBhasha delivers natural, calm Bangladeshi Bangla voice synthesis:

- **Native `bn-BD` Locale Priority:** Automatically selects the Bangladesh Bangla (`bn-BD`) Text-to-Speech voice (falling back gracefully to `bn-IN` / `bn` if unavailable) with a slightly measured, crystal-clear speech rate (`0.88x`) tuned for older listeners.
- **Structured Clinical Narration:** Reads brand name, strength, purpose in everyday Bangla, exact pill count for morning/noon/night, meal timing, and any active safety warning—for example:
  > *"নাপা এক্সটেন্ড ৬৬৫ মিলিগ্রাম, প্যারাসিটামল। জ্বর ও ব্যথার ওষুধ। সকালে ১টি এবং রাতে ১টি খাওয়ার পরে খাবেন।"*
- **Tactile & Ergonomic Voice Control:** Every major screen includes a high-contrast `PrimaryVoiceButton` (`64dp` minimum height, `16dp` rounded corners, `28dp` speaker icon, tactile haptic feedback on press) with immediate start/stop toggling so elderly users can replay instructions effortlessly.

---

## 9. WCAG AAA High-Contrast Clinical Design System

![MedBhasha WCAG AAA Clinical Color Palette and Bundled Bengali Typography System](docs/images/09_wcag_aaa_design_system.jpg)

### Engineered for Cataracts, Sunlight Glare & Bengali Conjunct Legibility

Professional clinical software never uses blinding `#FFFFFF` full-screen canvases or harsh `#000000` ink (which causes halation blur on OLED screens for elderly readers). MedBhasha implements a strict **WCAG AAA (7:1+ contrast ratio)** palette in `Color.kt`, `Type.kt`, `Theme.kt`, and `AccessibleComponents.kt`:

#### Clinical Color Tokens (`Color.kt`)

| UI Token Role | Hex Code | Contrast Ratio | Clinical Design Rationale |
| :--- | :---: | :---: | :--- |
| **App Background** (`background`) | `#F6F8F7` | — | Soft warm off-white/slate canvas that eliminates pure-white screen glare and eye fatigue. |
| **Card Surface** (`surface`) | `#FFFFFF` | `1.07 : 1` lift | Clean white medicine cards sit atop `#F6F8F7` with crisp `#D0D5DD` borders for effortless card separation. |
| **Primary Text** (`onBackground`) | `#101828` | **15.8 : 1 (AAA)** | Deep Charcoal-Ink prevents halation blurring on Bengali conjuncts (`যুক্তাক্ষর`) and dense numerals. |
| **Secondary Text** (`onSurfaceVariant`) | `#344054` | **10.2 : 1 (AAA)** | Slate-charcoal for dosage subtitles (`সকালে ১টি, রাতে ১টি`) and generic active salt labels. |
| **Primary Brand Action** (`primary`) | `#005A4E` | **7.9 : 1 (AAA)** | Deep Clinical Emerald Teal communicates medical trust while ensuring crisp `#FFFFFF` button text exceeds AAA. |
| **Verified Safe Match** (`tertiary`) | `#116B3A` on `#E6F4EC` | **8.4 : 1 (AAA)** | Forest Green badge paired with explicit icon + text (never color-only) when a medicine is verified safe. |
| **Pharmacist Confirm** (`secondary`) | `#8A4B08` on `#FEF3C7` | **7.6 : 1 (AAA)** | Amber-Bronze on warm cream whenever confidence `< 0.85` or LASA collision requires pharmacist verification. |
| **Critical Mismatch Alert** (`error`) | `#B42318` on `#FEE4E2` | **7.8 : 1 (AAA)** | High-visibility Crimson on soft rose tint for wrong foil strips, duplicate salts, or major DDInter conflicts. |

#### Bundled Bengali + Numeric Typography (`Type.kt`)

- **Local Bundled Fonts (`app/src/main/res/font/`):**
  - `noto_sans_bengali.ttf` (**Noto Sans Bengali**) — prevents system-font clipping of Bengali vowel marks (`কার`, `ফলা`, `যুক্তাক্ষর`).
  - `inter.ttf` (**Inter**) — crisp tabular-clarity numerals for milligram strengths (`665 mg`, `20 mg`) and regimen ratios (`1+0+1`).
- **Elderly-Minimum Scale & Line Height (`~1.45x`):**
  - `headlineLarge`: `26.sp` / `36.sp` line height
  - `titleLarge`: `22.sp` / `30.sp` line height
  - `titleMedium`: `19.sp` / `27.sp` line height
  - `bodyLarge`: `18.sp` / `26.sp` line height (strict `18.sp` minimum for patient reading)
  - `labelLarge`: `18.sp` / `24.sp` line height
- **Ergonomic Reusable Components (`AccessibleComponents.kt`):**
  - `PrimaryVoiceButton`: Minimum `64.dp` height, full-width, `16.dp` corner radius, `28.dp` icon, haptic click feedback.
  - `MedicineStatusCard`: `CardSurface`, `1.5.dp` outline, `20.dp` generous padding, icon + label status pill at top.
  - `DosageTimeBadge`: `48.dp+` touch targets for Morning (`সকাল`), Noon (`দুপুর`), and Night (`রাত`).

---

## 10. Offline Bangladeshi Medicine Catalog

<p align="center">
  <img src="docs/images/10_medicine_catalog_ui.jpg" alt="MedBhasha Offline Bangladeshi Medicine Catalog UI" width="360" />
</p>

### Instant Local Pharmacology Reference (`MedicineCatalogScreen.kt`)

Even without taking a photo or connecting to the internet, patients and caregivers can search the pre-populated **`medbhasha_v1.db`** SQLite catalog instantaneously:

- **100+ Widely Prescribed Bangladeshi Brands:** Covers everyday brands across Square, Beximco, Incepta, Renata, Healthcare, ACME, Opsonin, Aristopharma, Eskayef, and ACI (including `Napa`, `Napa Extend`, `Napa Extra`, `Ace`, `Seclo`, `Sergel`, `Losec`, `Lasix`, `Monas`, `Ecosprin`, `Amdocal`, `Bizoran`, `Comet`, `Fexo`, `Azith`, `Zimax`, `Clopid`, `Atova`, `Tory`, `Maxpro`, and more).
- **40+ Generic Salts & Combination Formulations:** Shows exact generic salt composition, strength, dosage form, therapeutic category, and plain-language Bangla purpose & caution notes.
- **Voice Read-Aloud on Every Entry:** Tapping any catalog item lets elderly users listen to its Bangla explanation immediately.

---

## 11. Tech Stack & Project Structure

### Core Technology Matrix

| Layer | Technology / Library | Version |
| :--- | :--- | :--- |
| **Language** | Kotlin (K2 Compiler) | `2.4.20` |
| **Build Toolchain** | Android Gradle Plugin (AGP) | `9.1.1` (`compileSdk 36`, `targetSdk 36`, `minSdk 24`) |
| **UI Framework** | Jetpack Compose + Material 3 + Adaptive Window Size Class | Compose BoM `2025.05.00` |
| **Navigation** | Navigation Compose (Type-Safe Routes) | `2.9.0` |
| **Camera Capture** | CameraX (`core`, `camera2`, `lifecycle`, `view`) | `1.6.2` |
| **Cloud Vision OCR** | Firebase AI Logic (`Firebase.ai`) + App Check (reCAPTCHA / Debug) | Firebase BoM `35.2.0` |
| **Local Database** | Android SQLite (`medbhasha_v1.db` + `SQLiteOpenHelper`) | Built-in Offline |
| **Concurrency & JSON** | Kotlinx Coroutines + Kotlinx Serialization JSON | `1.11.0` |
| **Voice Synthesis** | Android `TextToSpeech` (`bn-BD` prioritized) | Native Android |
| **Unit Testing** | JUnit 4 | `4.13.2` |

### Repository Map

```text
MedBhasha/
├── README.md                                        # Project documentation with 10 visual guides
├── PROJECT_RULES.md                                 # Non-negotiable clinical & engineering guardrails
├── docs/
│   ├── ARCHITECTURE.md                              # Deep technical architecture reference
│   └── images/                                      # 10 README documentation visuals (01–10)
├── gradle/
│   └── libs.versions.toml                           # Centralized Gradle Version Catalog
└── app/
    ├── build.gradle.kts                             # Android :app configuration & dependencies
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml                  # Permissions (CAMERA, POST_NOTIFICATIONS, INTERNET)
        │   ├── res/
        │   │   ├── font/                            # Bundled noto_sans_bengali.ttf & inter.ttf
        │   │   ├── drawable/                        # Adaptive icon vectors & hero illustration
        │   │   ├── mipmap-*/                        # Multi-density custom adaptive launcher icons
        │   │   └── values/                          # strings.xml & firebase_applet_config.xml
        │   └── kotlin/com/medbhasha/android/
        │       ├── MainActivity.kt                  # AppCheck init + edge-to-edge Compose host
        │       ├── ai/                              # AppCheckSetup.kt, GeminiVisionExtractor.kt
        │       ├── alarm/                           # PillAlarmScheduler.kt
        │       ├── data/                            # BanglaPharmacologySeed.kt, MedBhashaDatabase.kt
        │       ├── domain/                          # ClinicalModels.kt, BanglaClinicalStrings.kt
        │       ├── verification/                    # ImageQualityAnalyzer, FuzzyDrugResolver,
        │       │                                    # InteractionChecker, MedBhashaCoordinator
        │       ├── voice/                           # BanglaVoiceEngine.kt (bn-BD TTS)
        │       ├── viewmodel/                       # MedBhashaViewModel.kt (StateFlow)
        │       └── ui/
        │           ├── MedBhashaAppRoot.kt          # Adaptive Nav Bar / Nav Rail root
        │           ├── theme/                       # Color.kt, Type.kt, Theme.kt (WCAG AAA)
        │           ├── components/                  # AccessibleComponents.kt, ClinicalComponents.kt,
        │           │                                # CameraCaptureDialog.kt
        │           └── screens/                     # ScanPrescriptionScreen, StripReconcileScreen,
        │                                            # OfflinePillboxScreen, MedicineCatalogScreen
        └── test/kotlin/com/medbhasha/android/
            └── SafetyEngineTest.kt                  # 8 deterministic clinical safety unit tests
```

---

## 12. Build, Testing & Verification

### Build Debug APK

```bash
gradle :app:assembleDebug
```

### Run Clinical Safety Unit Tests

```bash
gradle :app:testDebugUnitTest
```

#### Verified Safety Test Suite (`SafetyEngineTest.kt` — 8/8 Passing)

| Test Case | Clinical Safety Property Verified |
| :--- | :--- |
| `confidenceGatekeeper_blocksLowConfidenceFromAutoScheduling` | Lines with `visionConfidence < 0.85` cannot auto-schedule and trigger Pharmacist Confirm. |
| `lasaCollisionGuard_blocksLosekBetweenLosecAndLasix` | Phonetic & edit-distance LASA guard blocks ambiguous `Losek` between Omeprazole and Furosemide. |
| `typoRecovery_resolvesNpaExt665ToNapaExtend` | Explicit strength (`665 mg`) cleanly disambiguates benign OCR typos (`Npa Ext`). |
| `duplicateSaltGuard_detectsNapaPlusAceParacetamol` | Flags duplicate `Paracetamol` across distinct commercial brands (`Napa` + `Ace`). |
| `ddinterGuard_detectsMajorAspirinClopidogrelInteraction` | Deterministic local DDInter table raises major bleeding warning with Bangla guidance. |
| `stripReconciliation_matchesSameGenericDifferentBrand` | Verifies equivalent generic foil strip substitution while alerting brand name difference clearly. |
| `stripReconciliation_blocksWrongGenericFoilStrip` | Immediately triggers Crimson Critical Mismatch Alert when a wrong salt strip is scanned. |
| `banglaVoiceFormatter_generatesElderlyFriendlyDosageScript` | Confirms clear, natural `bn-BD` speech output for Morning/Noon/Night + meal timing. |

---

## 13. Clinical Safety Disclaimer

> **Important Medical Notice:** MedBhasha is a medication literacy, optical transcription, and deterministic safety-check assistant designed to support patients and caregivers. It is **not** a substitute for a licensed physician or registered pharmacist. Never change, start, or discontinue any prescribed medicine without consulting a qualified healthcare professional. Whenever MedBhasha flags a **Pharmacist Confirmation (`ফার্মাসিস্টকে দেখান`)** or **Critical Mismatch Alert (`সতর্কতা`)**, verify the physical prescription and medicine foil strip directly with a registered pharmacist before taking a dose.
