# MedBhasha (মেডভাষা)

**Offline-First Bangladeshi Prescription, Foil Strip & Medication Safety Translator for Android**

[![Platform](https://img.shields.io/badge/Platform-Android%20API%2024%2B-005A4E?style=flat-square&logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-005A4E?style=flat-square&logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20WCAG%20AAA-116B3A?style=flat-square)](app/src/main/kotlin/com/medbhasha/android/ui/theme/Theme.kt)
[![DGDA Catalog](https://img.shields.io/badge/Offline%20Catalog-279%20Brands%20%7C%20114%20Generics%20%7C%2058%20DDInter%202.0-8A4B08?style=flat-square)](app/src/main/kotlin/com/medbhasha/android/data/BanglaPharmacologySeed.kt)
[![Tests](https://img.shields.io/badge/Clinical%20Safety%20Tests-15%2F15%20Passing-116B3A?style=flat-square)](app/src/test/kotlin/com/medbhasha/android/SafetyEngineTest.kt)
[![License: MIT](https://img.shields.io/badge/License-MIT-005A4E?style=flat-square)](LICENSE)

![MedBhasha Hero Showcase — Clinical Prescription, Foil Strip & Voice Safety Translator](docs/images/01_hero_banner.jpg)

> **MedBhasha (মেডভাষা)** helps Bangladeshi patients, family caregivers, and elderly users read handwritten prescriptions, verify pharmacy foil strips against prescribed generic salts, detect duplicate active ingredients, daily maximum overdose risks, and 58 major DDInter 2.0 drug-drug interactions deterministically offline, and interact via guided natural Bangla (`bn-BD`) voice commands.

---

## Table of Contents

1. [Clinical Mission & Why MedBhasha Exists](#1-clinical-mission--why-medbhasha-exists)
2. [End-to-End Deterministic Safety Architecture](#2-end-to-end-deterministic-safety-architecture)
3. [EXIF-Corrected Handwritten Prescription Scanner](#3-exif-corrected-handwritten-prescription-scanner)
4. [Pharmacy Foil Strip Reconciliation](#4-pharmacy-foil-strip-reconciliation)
5. [0.85 Confidence Gatekeeper & Multi-Candidate LASA Collision Guard](#5-085-confidence-gatekeeper--multi-candidate-lasa-collision-guard)
6. [Local SQLite DDInter 2.0, Duplicate Salt & Daily Overdose Shield](#6-local-sqlite-ddinter-20-duplicate-salt--daily-overdose-shield)
7. [Offline Pillbox & Daily Medication Alarm Schedule](#7-offline-pillbox--daily-medication-alarm-schedule)
8. [Bangla Voice Guidance (`bn-BD`) & Guided Push-to-Talk Assistant](#8-bangla-voice-guidance-bn-bd--guided-push-to-talk-assistant)
9. [WCAG AAA High-Contrast Clinical Design System](#9-wcag-aaa-high-contrast-clinical-design-system)
10. [Offline 2025–2026 DGDA Bangladeshi Medicine Catalog](#10-offline-20252026-dgda-bangladeshi-medicine-catalog)
11. [Tech Stack & Project Structure](#11-tech-stack--project-structure)
12. [Build, Testing & Verification](#12-build-testing--verification)
13. [Clinical Safety Disclaimer](#13-clinical-safety-disclaimer)
14. [License](#14-license)

---

## 1. Clinical Mission & Why MedBhasha Exists

In Bangladesh, outpatient prescriptions are frequently handwritten using English brand shorthand (`1+0+1`, `1+1+1+1`, `0+0+1`, `a.c.`, `p.c.`, `BD`, `TDS`, `QID`, `SOS`), while local pharmacies may dispense equivalent generic brands or inadvertently substitute **Look-Alike / Sound-Alike (LASA)** drugs. Elderly patients—many dealing with cataracts, low vision, or limited English literacy—face four recurring medication hazards:

- **Illegible brand shorthand:** Misreading a single handwritten letter can confuse a gastric medicine (`Losec` / Omeprazole) with a potent loop diuretic (`Lasix` / Furosemide).
- **Hidden duplicate active ingredients & daily overdose:** Taking two local brands sharing the same generic salt (such as `Napa Extend` + `Ace`, or `Naprox Plus` containing `Naproxen + Esomeprazole` alongside `Sergel`) risks liver toxicity or GI injury.
- **Wrong foil strip dispensed:** Opening a blister pack at home without verifying that the printed generic salt and milligram strength match the doctor's prescription.
- **Unsafe self-medication advice:** Free-form AI chatbots risk hallucinating advice to stop blood-pressure or cardiac drugs. MedBhasha strictly blocks all open medical advice with deterministic safety refusals.

MedBhasha addresses these hazards with **zero diagnostic LLM hallucinations**: cloud vision AI performs **only** structured optical transcription (`temperature = 0.0f`), while every brand lookup, printed-generic fallback, multi-candidate LASA check, duplicate salt alert, daily max-dose overdose calculation, DDInter 2.0 interaction rule, and Bangla voice command runs **100% deterministically on-device** against local SQLite (`medbhasha_v1.db`).

---

## 2. End-to-End Deterministic Safety Architecture

![MedBhasha End-to-End Deterministic Clinical Safety Pipeline](docs/images/02_system_architecture.jpg)

### Architectural Separation of Responsibilities

| Pipeline Stage | Component | Responsibility | Runs Offline? |
| :--- | :--- | :--- | :---: |
| **1. EXIF Optical Capture & Calibrated Quality Gate** | `CameraCaptureDialog.kt` + `MedBhashaAppRoot.kt` + `ImageQualityAnalyzer.kt` | Captures prescription or blister strip via CameraX (`1.6.2`) or Android Photo Picker, applies `ExifInterface` orientation rotation so portrait captures are always upright, decodes up to `1600px` with memory-safe `inSampleSize`, and checks sharpness, low light, and foil glare without false-rejecting white paper. | **Yes** |
| **2. Structured OCR Extraction** | `GeminiVisionExtractor.kt` + `AppCheckSetup.kt` | Calls Firebase AI Logic (`Firebase.ai`, `gemini-3.8-flash`, `temperature = 0.0f`) protected by App Check to transcribe brand text, **printed `suspectedGenericName`**, strength, frequency (`1+0+1`, `1+1+1+1`), meal timing, and raw `visionConfidence` into strict JSON (`Schema.obj`). **Never diagnoses or suggests alternatives.** | Cloud OCR |
| **3. Local Deterministic Resolver & Generic Fallback** | `MedBhashaDatabase.kt` + `BanglaPharmacologySeed.kt` + `BanglaPharmacologyExtendedSeed.kt` + `FuzzyDrugResolver.kt` | Resolves extracted lines against `medbhasha_v1.db` v2 (**279 DGDA Bangladeshi brands**, **114 generic salts & combos**) using Levenshtein + Jaro-Winkler + phonetic skeleton scoring, printed generic salt agreement boosts, and deterministic `GENERIC VERIFIED` fallback for unlisted regional brands. | **Yes** |
| **4. Safety Gatekeeper, DDInter 2.0 & Overdose Guard** | `MedBhashaCoordinator.kt` + `InteractionChecker.kt` | Enforces the `0.85` confidence floor, multi-candidate `0.10` LASA & phonetic collision guard, duplicate active salt detection, **58 curated DDInter 2.0 interaction rules**, **Daily Max-Dose Overdose Guard (`mg/day`)**, and 10 high-risk drug-class overlap checks. | **Yes** |
| **5. Guided Bangla Voice & Pillbox Alarms** | `BanglaVoiceEngine.kt` + `BanglaVoiceCommandRouter.kt` + `BanglaSpeechRecognizer.kt` + `PillAlarmScheduler.kt` | Converts verified schedules into warm `bn-BD` speech, routes spoken Bangla commands offline with a hard `SafetyRefusal` clinical guardrail, and schedules persistent local `AlarmManager` dose reminders. | **Yes** |

### Non-Negotiable Engineering Rules

1. **Zero LLM Clinical Judgment:** Gemini (`gemini-3.8-flash`) is constrained by a strict JSON schema (`responseMimeType = "application/json"`, `temperature = 0.0f`) solely for optical text transcription.
2. **Zero Client-Side API Keys:** No hardcoded Gemini API key exists anywhere in the APK; requests flow exclusively through Firebase AI Logic with Firebase App Check initialized before `setContent`.
3. **Fail-Safe Default:** Any uncertain (`< 0.85`), blurry, dark, or LASA-colliding extraction halts automatic scheduling and routes the patient to a mandatory Pharmacist Confirmation prompt.

---

## 3. EXIF-Corrected Handwritten Prescription Scanner

<p align="center">
  <img src="docs/images/03_prescription_scan_ui.jpg" alt="MedBhasha Prescription Scanner Screen — WCAG AAA High-Contrast UI" width="360" />
</p>

### How High-Accuracy Prescription Scanning Works

- **Informed Consent First:** On initial launch, MedBhasha presents a clear bilingual disclosure explaining that only the scanned photograph is sent for optical transcription while all medication verification, schedules, and safety checks remain strictly on-device.
- **EXIF Rotation + 1600px Clarity (`decodeAndResizeBitmap`):** Automatically reads JPEG `ExifInterface` orientation tags so portrait phone camera captures are rotated upright before OCR, preserving crisp `1600px` detail for dense doctor handwriting and tiny foil-strip generic prints.
- **Calibrated Pre-Flight Quality Gate (`ImageQualityAnalyzer`):**
  - Uses Laplacian focus variance to catch motion blur.
  - Detects dim indoor lighting (`MIN_MEAN_LUMA = 30.0`).
  - Tolerates clean white prescription paper (`88%` bright-pixel threshold) while catching metallic blister-foil flash washout (`34%` specular glare threshold).
- **Word-Boundary Bangladeshi Dosage Parser (`BanglaClinicalStrings`):**
  - Accurately parses `1+0+1`, `১+০+১`, `1+1+1+1` (`QID`/`QDS`), `TDS`, `BD`, `OD`, `HS`, `SOS`, Bangla/English durations (`৭ দিন`, `2 weeks`, `চলবে`), and meal timings (`a.c.` / `p.c.` using alphabetic lookarounds so brand names like `Ace` or `Paracetamol` are never misread as `ac` before meal).
- **Rich Clinical Verification Card (`ScanPrescriptionScreen`):**
  - Displays an upright preview thumbnail of the scanned photo, Brand & Strength (`Napa Extend 665 mg`), Active Generic Salt, Therapeutic Class, approximate BDT unit price, `Max mg/দিন` ceiling, `GENERIC VERIFIED` fallback badge when matched via printed salt, and one-tap **Bangla Voice Summary**.

---

## 4. Pharmacy Foil Strip Reconciliation

<p align="center">
  <img src="docs/images/04_strip_reconcile_ui.jpg" alt="MedBhasha Pharmacy Foil Strip Reconciliation Screen — Safe Match and Critical Mismatch Alerts" width="360" />
</p>

### Closing the Gap Between Doctor & Pharmacy

Even when a prescription is transcribed accurately, dispensing substitutions occur at pharmacies or when multiple blister strips sit in a household medicine box. The **Foil Strip Reconciliation** workflow (`StripReconcileScreen.kt`) searches all **279 local Bangladeshi brands** and deterministically compares any scanned blister foil against the prescribed medicine—using both brand text and the printed generic salt (`suspectedGenericName`):

| Reconciliation Outcome | Visual Badge (WCAG AAA) | Clinical Meaning |
| :--- | :--- | :--- |
| **Verified Safe Match** | Forest Green (`#116B3A` on `#E6F4EC`, **8.4:1**) | Foil strip matches both the prescribed active generic salt and exact milligram strength (clearly indicating when a pharmacy dispensed an equivalent Bangladeshi brand such as `Maxpro 20mg` for `Sergel 20mg`). |
| **Pharmacist Confirm** | Amber-Bronze (`#8A4B08` on `#FEF3C7`, **7.6:1**) | Low OCR confidence (`< 0.85`), glare obstruction, or LASA collision — directs the patient to confirm with a registered pharmacist before opening the blister. |
| **Critical Mismatch Alert** | Crimson (`#B42318` on `#FEE4E2`, **7.8:1**) | Wrong generic active ingredient OR wrong milligram strength (e.g., `40mg` dispensed instead of `20mg`) — stops the patient immediately with a high-visibility banner and spoken Bangla warning. |

---

## 5. 0.85 Confidence Gatekeeper & Multi-Candidate LASA Collision Guard

![MedBhasha 0.85 Confidence Threshold and LASA Collision Gatekeeper Flow](docs/images/05_lasa_confidence_gate.jpg)

### Deterministic Protection Against Look-Alike / Sound-Alike (LASA) Errors

Handwritten prescriptions frequently contain single-letter ambiguities that carry severe clinical risk. `FuzzyDrugResolver.kt` and `MedBhashaCoordinator.kt` enforce a multi-layer safety gate:

1. **Vision Confidence Floor (`< 0.85`):**
   Any extracted line with `visionConfidence < 0.85` is **never auto-scheduled** into the pillbox and is routed directly to `PharmacistConfirmationRequired`.
2. **Multi-Candidate LASA Margin & Phonetic Collision Guard (`margin < 0.10` or phonetic similarity `>= 0.82`):**
   - Evaluates the top distinct-generic candidates (score `>= 0.65`) rather than only the single runner-up, ensuring an unrelated prefix-sharing brand (like `Losita`) can never mask a critical phonetic collision sitting right behind it.
   - Example: Handwritten **`Losek`** triggers a mandatory phonetic collision block between **`Losec`** (*Omeprazole — gastric PPI*) and **`Lasix`** (*Furosemide — loop diuretic*), surfacing the required Bangla warning:
     > *"এই ওষুধের নামটি অস্পষ্ট, দয়া করে ফার্মাসিস্টকে দেখিয়ে নিশ্চিত হন"*
3. **Strength & Printed-Generic Disambiguation:**
   - When an explicit matching strength (such as `Npa Ext 665mg` -> `Napa Extend 665mg`) or clearly printed generic salt (`suspectedGenericName`) uniquely distinguishes the right drug, benign OCR typos resolve cleanly without unnecessary friction.
4. **Printed Generic Salt Fallback (`GENERIC VERIFIED`):**
   - If a regional Bangladeshi manufacturer's brand isn't in the 279-brand table yet, but the blister foil clearly prints a recognized generic salt (e.g., `Paracetamol`, `Empagliflozin`, `Montelukast`) at `>= 0.85` confidence, MedBhasha deterministically verifies its active ingredient, Bangla explanation, interactions, and daily max dose.

---

## 6. Local SQLite DDInter 2.0, Duplicate Salt & Daily Overdose Shield

![MedBhasha Local SQLite DDInter Drug Interaction and Duplicate Paracetamol Shield](docs/images/06_ddinter_interaction_shield.jpg)

### Zero-Latency, Zero-Hallucination Clinical Safety Engine

All pharmacology knowledge lives offline inside **`medbhasha_v1.db`** (schema v2 with non-destructive `refreshCatalogTables` migration that upgrades catalog tables without erasing user schedules or dose logs) and is evaluated deterministically by `InteractionChecker.kt`:

- **Duplicate Active Ingredient Detection (Single & Combination Drugs):**
  Decomposes multi-salt Bangladeshi combinations into individual `saltComponents`:
  - **`Napa`** (`Paracetamol`) + **`Ace`** (`Paracetamol`) -> Crimson Duplicate Salt Alert.
  - **`Napa Extra`** (`Paracetamol + Caffeine`) + **`Ace`** (`Paracetamol`) -> Duplicate Paracetamol Alert.
  - **`Naprox Plus`** (`Naproxen 500mg + Esomeprazole 20mg`) + **`Sergel`** (`Esomeprazole`) -> Duplicate Esomeprazole Alert AND Naproxen/Esomeprazole DDInter checks!
- **Daily Max-Dose Overdose Guard (`AlertType.DAILY_MAX_DOSE_EXCEEDED`):**
  Deterministically extracts primary milligram strengths (`extractPrimaryStrengthMg`), sums `(morning + noon + night) * unitMg` across scanned lines and active pillbox entries for every active generic, and fires a `CONTRAINDICATED` Crimson Overdose Alert whenever daily intake exceeds safe limits (e.g., cumulative **Paracetamol > `4000 mg/day`**).
- **58 Curated DDInter 2.0 Clinical Interaction Rules:**
  Covers critical real-world outpatient interactions across Bangladesh:
  - **Contraindicated / Life-Threatening:** `Ciprofloxacin + Tizanidine` (severe hypotension/sedation), `Sacubitril/Valsartan (ARNI) + ACE Inhibitor` (angioedema), `Nitrate + Sildenafil`.
  - **Major Clinical Conflicts:** `Esomeprazole/Omeprazole + Clopidogrel` (CYP2C19 attenuation), `Warfarin / Rivaroxaban + NSAIDs/Aspirin` (bleeding), `Metformin + Contrast/Renal Risk`, `ARB/ACEI + Spironolactone` (hyperkalemia), `Ciprofloxacin + Glimepiride` (severe hypoglycemia), `Clonazepam + Tramadol` (CNS depression), `Citalopram/Escitalopram + Ondansetron` (QT prolongation).
  - **Absorption & Timing Alerts:** `Levothyroxine (Thyrox) + Calcium/Iron/PPI` (4-hour spacing requirement), `Ciprofloxacin/Azithromycin + Calcium/Antacid` (chelation reduction).
- **10 Therapeutic Class Overlap Guards:** Flags unintended stacking of two different `NSAIDs`, `PPIs`, `ARBs`, `ACE Inhibitors`, `Beta-Blockers`, `Statins`, `SGLT2 Inhibitors`, `DPP-4 Inhibitors`, `Benzodiazepines`, or `Antihistamines`.

---

## 7. Offline Pillbox & Daily Medication Alarm Schedule

<p align="center">
  <img src="docs/images/07_offline_pillbox_ui.jpg" alt="MedBhasha Offline Pillbox and Daily Alarm Schedule UI" width="360" />
</p>

### Built for Reliability Without Internet Connectivity

Once prescriptions are verified, patients rarely maintain continuous mobile data at home. `OfflinePillboxScreen.kt` and `PillAlarmScheduler.kt` operate **100% offline**:

- **Time-of-Day Visual Anchoring (`DosageTimeBadge`):**
  Every medication displays unmistakable visual time slots with `48dp+` touch targets:
  - **Morning (`সকাল`)** — `08:00 AM`
  - **Noon (`দুপুর`)** — `01:30 PM`
  - **Night (`রাত`)** — `09:00 PM`
- **Explicit Meal Timing Tags:** Clear Bangla pills distinguish **Before Meal (`খাবার ৩০ মিনিট আগে`)**, **With Meal (`খাবারের সাথে`)**, and **After Meal (`খাবার পরে`)**.
- **Live Pillbox Cross-Check:** Automatically runs all 58 DDInter 2.0 rules, duplicate salt checks, and daily max-dose overdose calculations across all saved medicines—not just the current scan.
- **Persistent Local Reminders:** Verified medicines persist in `medbhasha_v1.db` and schedule Android `AlarmManager` notifications with daily taken-tracking (`dose_log`). Unconfirmed LASA or `< 0.85` entries are strictly excluded from automatic scheduling.

---

## 8. Bangla Voice Guidance (`bn-BD`) & Guided Push-to-Talk Assistant

![Elderly Patient Listening to MedBhasha Bangla Voice Medication Guidance](docs/images/08_bangla_voice_guidance.jpg)

### Accessible Audio-First Experience (`BanglaVoiceEngine` + `BanglaVoiceCommandRouter`)

For older adults with cataracts, diabetic retinopathy, or limited reading fluency, MedBhasha pairs crystal-clear Bangla Text-to-Speech with a **100% Offline Guided Bangla Voice Assistant**:

- **Native `bn-BD` Text-to-Speech (`BanglaVoiceEngine.kt`):**
  Automatically prioritizes Bangladesh Bangla (`bn-BD`) at a measured, elderly-friendly speech rate (`0.88x`), reading brand name, strength, everyday Bangla purpose, morning/noon/night pill counts, meal timing, and active safety alerts.
- **Persistent Push-to-Talk Bar (`মুখে বলুন • Guided Bangla Voice`):**
  Uses Android `SpeechRecognizer` (`bn-BD` locale) guarded by `SpeechRecognizer.isRecognitionAvailable(context)` and runtime `RECORD_AUDIO` permission (gracefully hidden on devices without speech services) to route deterministic offline commands:
  - *"সকালে কী ওষুধ খাবো"* / *"দুপুরে..."* / *"রাতে..."* -> Reads that exact time slot's verified offline pillbox schedule aloud.
  - *"ওষুধের পাতা মেলান"* -> Jumps to Strip Reconciliation and launches the foil-strip camera.
  - *"প্রেসক্রিপশন স্ক্যান করুন"* -> Jumps to Prescription Scanner and opens the camera.
  - *"খাইয়েছি"* / *"খেয়েছি"* -> Marks the active time slot's pending dose as taken.
  - *"এটা কিসের ওষুধ"* -> Explains the current medicine's generic salt and Bangla purpose aloud.
- **Hard Clinical Safety Refusal Guardrail (`VoiceIntent.SafetyRefusal`):**
  Any spoken query asking to stop medicine, double a dose, switch drugs, or report adverse symptoms (*"বন্ধ"*, *"ছেড়ে দিব"*, *"বদলাবো"*, *"ডাবল খাবো"*, *"মাথা ঘুর"*, *"বমি"*, *"বুক ব্যথা"*, *"শ্বাসকষ্ট"*, *"রক্তপাত"*) immediately triggers a fixed, non-AI Amber Warning and spoken Bangla refusal directing the patient to contact their doctor promptly.

---

## 9. WCAG AAA High-Contrast Clinical Design System

![MedBhasha WCAG AAA Clinical Color Palette and Bundled Bengali Typography System](docs/images/09_wcag_aaa_design_system.jpg)

### Engineered for Cataracts, Sunlight Glare & Bengali Conjunct Legibility

Professional clinical UIs never use glaring pure `#FFFFFF` full-screen canvases or harsh `#000000` ink (which causes halation blur on OLED screens). MedBhasha implements a strict **WCAG AAA (7:1+ contrast ratio)** palette across `Color.kt`, `Type.kt`, `Theme.kt`, and `AccessibleComponents.kt`:

#### Clinical Color Tokens (`Color.kt`)

| UI Token Role | Hex Code | Contrast Ratio | Clinical Design Rationale |
| :--- | :---: | :---: | :--- |
| **App Background** (`background`) | `#F6F8F7` | — | Soft warm off-white/slate canvas that eliminates pure-white screen glare and eye strain. |
| **Card Surface** (`surface`) | `#FFFFFF` | `1.07 : 1` lift | Clean white medicine cards sit atop `#F6F8F7` with crisp `#D0D5DD` borders for instant visual separation. |
| **Primary Text** (`onBackground`) | `#101828` | **15.8 : 1 (AAA)** | Deep Charcoal-Ink prevents halation blurring on Bengali conjuncts (`যুক্তাক্ষর`) and dense numerals. |
| **Secondary Text** (`onSurfaceVariant`) | `#344054` | **10.2 : 1 (AAA)** | Slate-charcoal for dosage timing (`সকালে ১টি, রাতে ১টি`) and generic active salt subtitles. |
| **Primary Brand Action** (`primary`) | `#005A4E` | **7.9 : 1 (AAA)** | Deep Clinical Emerald Teal communicates medical trust while guaranteeing `#FFFFFF` button text passes strict AAA. |
| **Verified Safe Match** (`tertiary`) | `#116B3A` on `#E6F4EC` | **8.4 : 1 (AAA)** | Forest Green badge paired with explicit icon + text (never color-only) when a medicine or strip is verified safe. |
| **Pharmacist Confirm** (`secondary`) | `#8A4B08` on `#FEF3C7` | **7.6 : 1 (AAA)** | Amber-Bronze on warm cream whenever confidence `< 0.85`, LASA collision, or voice safety refusal triggers. |
| **Critical Mismatch Alert** (`error`) | `#B42318` on `#FEE4E2` | **7.8 : 1 (AAA)** | High-visibility Crimson on soft rose tint for wrong foil strips, duplicate salts, overdose risk, or major DDInter conflicts. |

#### Bundled Bengali + Numeric Typography (`Type.kt`)

- **Local Bundled Fonts (`app/src/main/res/font/`):**
  - `noto_sans_bengali.ttf` (**Noto Sans Bengali**) — prevents system-font clipping of Bengali vowel marks (`কার`, `ফলা`, `যুক্তাক্ষর`).
  - `inter.ttf` (**Inter**) — crisp tabular-clarity numerals for milligram strengths (`665 mg`, `500mg+20mg`) and regimen ratios (`1+0+1`).
- **Elderly-Minimum Scale & Line Height (`~1.45x`):**
  - `headlineLarge`: `26.sp` / `36.sp` • `titleLarge`: `22.sp` / `30.sp` • `titleMedium`: `19.sp` / `27.sp` • `bodyLarge`: `18.sp` / `26.sp` • `labelLarge`: `18.sp` / `24.sp`.
- **Ergonomic Reusable Components (`AccessibleComponents.kt`):**
  - `PrimaryVoiceButton`: Minimum `64.dp` height, full-width, `16.dp` corners, `28.dp` speaker icon, haptic feedback.
  - `MedicineStatusCard`: `CardSurface`, `1.5.dp` outline, `20.dp` padding, icon + text status pill at top.
  - `DosageTimeBadge`: `48.dp+` touch targets for Morning (`সকাল`), Noon (`দুপুর`), and Night (`রাত`).

---

## 10. Offline 2025–2026 DGDA Bangladeshi Medicine Catalog

<p align="center">
  <img src="docs/images/10_medicine_catalog_ui.jpg" alt="MedBhasha Offline Bangladeshi Medicine Catalog UI" width="360" />
</p>

### Instant Local Pharmacology Reference (`MedicineCatalogScreen.kt`)

Even without scanning a photo or connecting to the internet, patients and caregivers can browse and cross-check the pre-populated **`medbhasha_v1.db`** SQLite catalog instantaneously:

- **279 DGDA-Registered Bangladeshi Brands** across Square, Beximco, Incepta, Renata, Healthcare, ACME, Opsonin, Aristopharma, Eskayef, ACI, Radiant, and Drug International — covering modern 2025–2026 prescriptions including `Napa / Napa Extend / Napa Extra`, `Ace`, `Sergel`, `Seclo`, `Maxpro`, `Dexilant / Dexlan`, `Vonoprazan (Vonol / Vonofast)`, `Naprox Plus`, `Empagliflozin (Jardiance / Empaglif)`, `Dapagliflozin (Forxiga / Dapaglif)`, `Linagliptin + Metformin (Lina-M / Linatab-M)`, `Telmisartan + Amlodipine (Twynsta / Telma-A)`, `Sacubitril + Valsartan (Sacub / Vymada)`, `Clopid / Clopid-AS`, `Rivaroxaban (Rivarox)`, `Bilastine (Bilatin)`, `Rupatadine (Rupa)`, `Augmentin / Moxaclav`, `Cefuroxime (Kilbac)`, `Levofloxacin (Levoxin)`, `Pregabalin (Prelica)`, `Clonazepam (Rivotril / Epitra)`, `Escitalopram (Losita)`, `Tizanidine (Tizan)`, `Levothyroxine (Thyrox)`, `Coralcal-D`, `Neuro-B`, and more.
- **114 Generic Salts & Combinations** with therapeutic class, everyday Bangla purpose, Bangla caution warnings, BDT unit prices, and `Max mg/day` limits.
- **9 Therapeutic Category Filter Chips:** `All`, `Gastric / PPI`, `Pain & Fever`, `Heart & BP`, `Diabetes`, `Antibiotics`, `Respiratory`, `Neuro & Sleep`, and `Vitamins & Thyroid`.
- **Offline Multi-Drug Interaction Checker:** Tap any combination of brands in the catalog to run instant offline duplicate-salt and DDInter 2.0 checks, or add directly to the Offline Pillbox and Foil Strip Reconciler.

---

## 11. Tech Stack & Project Structure

### Core Technology Matrix

| Layer | Technology / Library | Version |
| :--- | :--- | :--- |
| **Language** | Kotlin (K2 Compiler) | `2.4.20` |
| **Build Toolchain** | Android Gradle Plugin (AGP) | `9.1.1` (`compileSdk 36`, `targetSdk 36`, `minSdk 24`) |
| **UI Framework** | Jetpack Compose + Material 3 + Adaptive Window Size Class | Compose BoM `2025.05.00` |
| **Navigation** | Navigation Compose (Type-Safe `@Serializable` Routes) | `2.9.0` |
| **Camera & EXIF** | CameraX (`core`, `camera2`, `lifecycle`, `view`) + `androidx.exifinterface` | `1.6.2` / `1.4.1` |
| **Cloud Vision OCR** | Firebase AI Logic (`Firebase.ai`, `gemini-3.8-flash`) + App Check | Firebase BoM `35.2.0` |
| **Local Database** | Android SQLite (`medbhasha_v1.db` v2 via `SQLiteOpenHelper`) | Built-in Offline |
| **Concurrency & JSON** | Kotlinx Coroutines + Kotlinx Serialization JSON | `1.11.0` |
| **Voice I/O** | Android `TextToSpeech` (`bn-BD`) + `SpeechRecognizer` (`bn-BD`) | Native Android |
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
        │   ├── AndroidManifest.xml                  # Permissions (CAMERA, RECORD_AUDIO, POST_NOTIFICATIONS, INTERNET) + RecognitionService query
        │   ├── res/
        │   │   ├── font/                            # Bundled noto_sans_bengali.ttf & inter.ttf
        │   │   ├── drawable/                        # Adaptive icon vectors & hero illustration
        │   │   ├── mipmap-*/                        # Multi-density custom adaptive launcher icons
        │   │   └── values/                          # strings.xml & firebase_applet_config.xml
        │   └── kotlin/com/medbhasha/android/
        │       ├── MainActivity.kt                  # AppCheck init + edge-to-edge Compose host
        │       ├── ai/                              # AppCheckSetup.kt, GeminiVisionExtractor.kt
        │       ├── alarm/                           # PillAlarmScheduler.kt
        │       ├── data/                            # BanglaPharmacologySeed.kt, BanglaPharmacologyExtendedSeed.kt,
        │       │                                    # MedBhashaDatabase.kt (v2 SQLite)
        │       ├── domain/                          # ClinicalModels.kt, BanglaClinicalStrings.kt
        │       ├── verification/                    # ImageQualityAnalyzer, FuzzyDrugResolver,
        │       │                                    # InteractionChecker, MedBhashaCoordinator
        │       ├── voice/                           # BanglaVoiceEngine.kt (bn-BD TTS),
        │       │                                    # BanglaVoiceCommandRouter.kt, BanglaSpeechRecognizer.kt
        │       ├── viewmodel/                       # MedBhashaViewModel.kt (StateFlow + Categories + Voice)
        │       └── ui/
        │           ├── MedBhashaAppRoot.kt          # Adaptive Nav Bar / Nav Rail + Guided Voice Bar + EXIF Decoder
        │           ├── theme/                       # Color.kt, Type.kt, Theme.kt (WCAG AAA)
        │           ├── components/                  # AccessibleComponents.kt, ClinicalComponents.kt,
        │           │                                # CameraCaptureDialog.kt
        │           └── screens/                     # ScanPrescriptionScreen, StripReconcileScreen,
        │                                            # OfflinePillboxScreen, MedicineCatalogScreen
        └── test/kotlin/com/medbhasha/android/
            └── SafetyEngineTest.kt                  # 15 deterministic clinical safety & dataset unit tests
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

#### Verified Safety Test Suite (`SafetyEngineTest.kt` — 15/15 Passing)

| # | Test Case | Clinical Safety Property Verified |
| :-: | :--- | :--- |
| 1 | `typoRecovery_resolvesNpaExt665ToNapaExtend` | Explicit strength (`665mg`) cleanly disambiguates benign OCR typos (`Npa Ext` -> `Napa Extend`). |
| 2 | `confidenceGatekeeper_blocksBelow085` | Lines with `visionConfidence < 0.85` cannot auto-schedule and trigger mandatory Pharmacist Confirm. |
| 3 | `lasaCollisionGuard_blocksLosekBetweenLosecAndLasix` | Multi-candidate phonetic & edit-distance LASA guard blocks ambiguous `Losek` between Omeprazole and Furosemide even with 279 brands loaded. |
| 4 | `duplicateSaltCheck_flagsNapaAndAceAsMajorParacetamolDuplicate` | Flags duplicate `Paracetamol` across distinct commercial brands (`Napa` + `Ace`). |
| 5 | `combinationSaltCheck_flagsNapaExtraAndAceAsDuplicateParacetamol` | Decomposes combination `Napa Extra` (`Paracetamol + Caffeine`) to flag hidden duplicate Paracetamol with `Ace`. |
| 6 | `ddInterCheck_flagsMaxproAndClopidAsMajorInteraction` | Local SQLite DDInter table raises major CYP2C19 interaction alert for `Maxpro` + `Clopid`. |
| 7 | `stripReconciliation_detectsStrengthMismatchAndEquivalentGenericMatch` | Matches equivalent generic brand (`Sergel 20mg` vs `Maxpro 20mg`) while triggering Crimson Mismatch on wrong strength (`40mg`) or wrong salt (`Napa 500mg`). |
| 8 | `bangladeshiDosageParser_andBanglaVoiceScriptWorkDeterministically` | Parses Bangla digits (`১+০+১`, `খাবার আগে`, `৭ দিন`) and generates natural `bn-BD` voice narration. |
| 9 | `datasetIntegrity_expandedDgdaCatalogAndDdInterRulesHaveNoBrokenReferences` | Verifies zero duplicate IDs and zero broken generic references across all **279 brands**, **114 generics**, and **58 DDInter rules**. |
| 10 | `dosageParser_wordBoundaryAcPcFix_andFourSlotParsing` | Proves `Ace 500mg` never falsely parses as `ac` (before meal), dotted `a.c.` / `p.c.` parse accurately, and 4-slot `1+1+1+1` (`QID`) totals 4 daily doses. |
| 11 | `naproxPlusDualSalt_flagsBothDuplicateEsomeprazoleAndClopidogrelInteraction` | Verifies true BD dual-salt `Naprox Plus` (`Naproxen 500mg + Esomeprazole 20mg`) flags BOTH duplicate Esomeprazole with `Sergel` AND major DDInter alert with `Clopid`. |
| 12 | `expandedDdInterRules_detectsContraindicatedCiprofloxacinTizanidineAndThyroidSpacing` | Confirms `CONTRAINDICATED` `Ciprofloxacin + Tizanidine` alert and `Levothyroxine + Calcium` 4-hour spacing warning. |
| 13 | `dailyMaxDoseGuard_flagsParacetamolOverdoseAbove4000mgAndAllowsSafeRegimen` | Flags `CONTRAINDICATED` `DAILY_MAX_DOSE_EXCEEDED` when combined Paracetamol exceeds `4000 mg/day` while allowing safe daily regimens. |
| 14 | `printedGenericFallback_verifiesUnlistedRegionalBrandUsingPrintedGenericSalt` | Deterministically verifies an unlisted local brand (`LocalCure-P 500mg`) via its clearly printed generic salt (`Paracetamol`). |
| 15 | `guidedBanglaVoiceRouter_enforcesHardSafetyRefusalAndDeterministicIntents` | Enforces hard `SafetyRefusal` on stopping medicine / doubling doses / dizziness while deterministically routing Bangla schedule, scanner, and dose-taken commands. |

---

## 13. Clinical Safety Disclaimer

> **Important Medical Notice:** MedBhasha is a medication literacy, optical transcription, and deterministic safety-check assistant designed to support patients and caregivers under the Bangladesh Drug & Cosmetics Act 2023. It is **not** a substitute for a licensed physician or registered pharmacist. Never change, start, or discontinue any prescribed medicine without consulting a qualified healthcare professional. Whenever MedBhasha flags a **Pharmacist Confirmation (`ফার্মাসিস্টকে দেখান`)**, **Critical Mismatch Alert (`সতর্কতা`)**, or **Daily Overdose Warning**, verify the physical prescription and medicine foil strip directly with a registered pharmacist before taking a dose.

---

## 14. License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.
