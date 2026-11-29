# MedBhasha (মেডভাষা) — Engineering & Clinical Safety Contract

## Strict Engineering & Safety Rules (Non-Negotiable)
1. **No Diagnostic Hallucinations (Bangladesh Drug & Cosmetics Act 2023 SaMD Boundary):**
   - MedBhasha only performs read-only prescription optical transcription (`gemini-2.5-flash` via `responseSchema`), pharmacy strip reconciliation, Bangla literacy explanation, and offline dose scheduling.
   - Never use an LLM to infer drug-drug interactions, suggest alternative drugs, diagnose disease, or instruct a patient to stop prescribed therapy.
   - All generic salt resolution, duplicate active ingredient alerts, and DDInter interaction warnings execute deterministically via SQLDelight (`medbhasha_v1.db`) and Kotlin logic.
2. **Confidence Gatekeeper (`0.85`) & LASA Margin (`0.10`):**
   - Any extracted medicine item with `visionConfidence < 0.85` OR a Look-Alike/Sound-Alike (LASA) brand collision across distinct generic salts (`similarity_margin < 0.10`) MUST be flagged `PharmacistConfirmationRequired` with a Bangla pharmacist verification alert (`"এই ওষুধের নামটি অস্পষ্ট, দয়া করে ফার্মাসিস্টকে দেখিয়ে নিশ্চিত হন"`) and blocked from auto-scheduling until explicitly confirmed.
3. **API Key Security:**
   - Never ship `GOOGLE_API_KEY` or `GEMINI_API_KEY` inside the Android/Desktop client module.
   - All live Gemini API calls run exclusively inside `:server` (Ktor gateway) using `com.google.genai:google-genai-kotlin:2.3.0` reading environment variables.
4. **16GB RAM Host Discipline:**
   - `gradle.properties` sets `org.gradle.jvmargs=-Xmx3072m` and `kotlin.daemon.jvmargs=-Xmx2048m`.
   - Targets `androidLibrary` and `jvm("desktop")` only.
5. **Zero Stubs or Placeholders:**
   - All modules compile and run cleanly with automated tests and benchmarks.
