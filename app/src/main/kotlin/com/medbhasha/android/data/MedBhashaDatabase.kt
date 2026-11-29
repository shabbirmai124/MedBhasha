package com.medbhasha.android.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.medbhasha.android.domain.BanglaClinicalStrings
import com.medbhasha.android.domain.BdBrandRecord
import com.medbhasha.android.domain.DatabaseStats
import com.medbhasha.android.domain.DoseSlot
import com.medbhasha.android.domain.DrugInteractionRecord
import com.medbhasha.android.domain.GenericSaltRecord
import com.medbhasha.android.domain.InteractionSeverity
import com.medbhasha.android.domain.MealInstruction
import com.medbhasha.android.domain.MedicationScheduleItem
import java.io.File

interface MedBhashaRepository {
    fun getDatabaseStats(): DatabaseStats
    fun getAllBrands(): List<BdBrandRecord>
    fun getAllGenerics(): List<GenericSaltRecord>
    fun searchBrands(query: String, limit: Int = 25): List<BdBrandRecord>
    fun findExactByNormalizedName(normalizedName: String): List<BdBrandRecord>
    fun findGenericById(genericId: String): GenericSaltRecord?
    fun findInteractionsBetween(genericAId: String, genericBId: String): List<DrugInteractionRecord>
    fun getActiveSchedules(): List<MedicationScheduleItem>
    fun insertSchedule(item: MedicationScheduleItem): Long
    fun deleteSchedule(scheduleId: Long)
    fun getTakenDoseKeys(dateKey: String): Set<String>
    fun toggleDoseTaken(scheduleId: Long, dateKey: String, slot: DoseSlot, nowEpochMs: Long): Boolean
}

class MedBhashaSqliteHelper(
    private val context: Context,
) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    init {
        bootstrapPrebuiltAssetIfPresent()
    }

    private fun bootstrapPrebuiltAssetIfPresent() {
        val dbFile: File = context.getDatabasePath(DB_NAME)
        if (dbFile.exists()) return
        val hasAsset = runCatching {
            context.assets.list("")?.contains(DB_NAME) == true
        }.getOrDefault(false)
        if (hasAsset) {
            dbFile.parentFile?.mkdirs()
            runCatching {
                context.assets.open(DB_NAME).use { input ->
                    dbFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS generic_salt (
                generic_id TEXT PRIMARY KEY,
                generic_name TEXT NOT NULL,
                salt_components TEXT NOT NULL,
                drug_class TEXT NOT NULL,
                bangla_purpose TEXT NOT NULL,
                bangla_warning TEXT NOT NULL,
                english_purpose TEXT NOT NULL,
                max_daily_mg INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bd_brand (
                brand_id INTEGER PRIMARY KEY AUTOINCREMENT,
                brand_name TEXT NOT NULL,
                normalized_name TEXT NOT NULL,
                dosage_form TEXT NOT NULL,
                strength TEXT NOT NULL,
                manufacturer TEXT NOT NULL,
                generic_id TEXT NOT NULL,
                unit_price_bdt REAL NOT NULL DEFAULT 0.0,
                FOREIGN KEY (generic_id) REFERENCES generic_salt(generic_id)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bd_brand_norm ON bd_brand(normalized_name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bd_brand_generic ON bd_brand(generic_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS drug_interaction (
                interaction_id INTEGER PRIMARY KEY AUTOINCREMENT,
                generic_a_id TEXT NOT NULL,
                generic_b_id TEXT NOT NULL,
                severity TEXT NOT NULL,
                bangla_warning TEXT NOT NULL,
                english_warning TEXT NOT NULL,
                mechanism TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_interaction_pair ON drug_interaction(generic_a_id, generic_b_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS active_schedule (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                brand_name TEXT NOT NULL,
                generic_id TEXT NOT NULL,
                generic_name TEXT NOT NULL,
                strength TEXT NOT NULL,
                dosage_form TEXT NOT NULL,
                morning_qty INTEGER NOT NULL,
                noon_qty INTEGER NOT NULL,
                night_qty INTEGER NOT NULL,
                meal_instruction TEXT NOT NULL,
                duration_days INTEGER,
                is_continuous INTEGER NOT NULL DEFAULT 0,
                bangla_tts_script TEXT NOT NULL,
                english_script TEXT NOT NULL,
                is_pharmacist_verified INTEGER NOT NULL DEFAULT 1,
                created_at_epoch_ms INTEGER NOT NULL,
                is_active INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS dose_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                schedule_id INTEGER NOT NULL,
                date_key TEXT NOT NULL,
                slot TEXT NOT NULL,
                taken_at_epoch_ms INTEGER NOT NULL,
                UNIQUE(schedule_id, date_key, slot)
            )
            """.trimIndent(),
        )

        seedCatalogIfEmpty(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        if (oldVersion < 2) {
            refreshCatalogTables(db)
        }
    }

    private fun seedCatalogIfEmpty(db: SQLiteDatabase) {
        val count = db.rawQuery("SELECT COUNT(*) FROM bd_brand", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count >= BanglaPharmacologySeed.brands.size) return
        refreshCatalogTables(db)
    }

    private fun refreshCatalogTables(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            db.delete("bd_brand", null, null)
            db.delete("drug_interaction", null, null)
            db.delete("generic_salt", null, null)

            for (g in BanglaPharmacologySeed.generics) {
                val cv = ContentValues().apply {
                    put("generic_id", g.genericId)
                    put("generic_name", g.genericName)
                    put("salt_components", g.saltComponents.joinToString("|"))
                    put("drug_class", g.drugClass)
                    put("bangla_purpose", g.banglaPurpose)
                    put("bangla_warning", g.banglaWarning)
                    put("english_purpose", g.englishPurpose)
                    put("max_daily_mg", g.maxDailyMg)
                }
                db.insertWithOnConflict("generic_salt", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            for (b in BanglaPharmacologySeed.brands) {
                val cv = ContentValues().apply {
                    put("brand_id", b.brandId)
                    put("brand_name", b.brandName)
                    put("normalized_name", b.normalizedName)
                    put("dosage_form", b.dosageForm)
                    put("strength", b.strength)
                    put("manufacturer", b.manufacturer)
                    put("generic_id", b.genericId)
                    put("unit_price_bdt", b.unitPriceBdt)
                }
                db.insertWithOnConflict("bd_brand", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            for (inter in BanglaPharmacologySeed.interactions) {
                val cv = ContentValues().apply {
                    put("interaction_id", inter.interactionId)
                    put("generic_a_id", inter.genericAId)
                    put("generic_b_id", inter.genericBId)
                    put("severity", inter.severity.name)
                    put("bangla_warning", inter.banglaWarning)
                    put("english_warning", inter.englishWarning)
                    put("mechanism", inter.mechanism)
                }
                db.insertWithOnConflict("drug_interaction", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        const val DB_NAME = "medbhasha_v1.db"
        const val DB_VERSION = 2
    }
}

class SqliteMedBhashaRepository(
    context: Context,
) : MedBhashaRepository {

    private val helper = MedBhashaSqliteHelper(context.applicationContext)

    override fun getDatabaseStats(): DatabaseStats {
        val db = helper.readableDatabase
        fun countOf(table: String, where: String? = null): Int {
            val sql = if (where != null) "SELECT COUNT(*) FROM $table WHERE $where" else "SELECT COUNT(*) FROM $table"
            return db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        }
        return DatabaseStats(
            brandCount = countOf("bd_brand"),
            genericCount = countOf("generic_salt"),
            interactionCount = countOf("drug_interaction"),
            activeScheduleCount = countOf("active_schedule", "is_active = 1"),
        )
    }

    override fun getAllBrands(): List<BdBrandRecord> {
        val db = helper.readableDatabase
        return queryBrands(
            db,
            """
            SELECT b.brand_id, b.brand_name, b.normalized_name, b.dosage_form, b.strength,
                   b.manufacturer, b.generic_id, b.unit_price_bdt,
                   g.generic_name, g.salt_components, g.drug_class,
                   g.bangla_purpose, g.bangla_warning, g.english_purpose, g.max_daily_mg
            FROM bd_brand b
            INNER JOIN generic_salt g ON b.generic_id = g.generic_id
            ORDER BY b.brand_name ASC
            """.trimIndent(),
            null,
        )
    }

    override fun getAllGenerics(): List<GenericSaltRecord> {
        val db = helper.readableDatabase
        val list = mutableListOf<GenericSaltRecord>()
        db.rawQuery(
            """
            SELECT generic_id, generic_name, salt_components, drug_class,
                   bangla_purpose, bangla_warning, english_purpose, max_daily_mg
            FROM generic_salt
            ORDER BY generic_name ASC
            """.trimIndent(),
            null,
        ).use { c ->
            while (c.moveToNext()) {
                list += GenericSaltRecord(
                    genericId = c.getString(0),
                    genericName = c.getString(1),
                    saltComponents = c.getString(2).split('|').filter { it.isNotBlank() },
                    drugClass = c.getString(3),
                    banglaPurpose = c.getString(4),
                    banglaWarning = c.getString(5),
                    englishPurpose = c.getString(6),
                    maxDailyMg = c.getInt(7),
                )
            }
        }
        return list
    }

    override fun searchBrands(query: String, limit: Int): List<BdBrandRecord> {
        val db = helper.readableDatabase
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return getAllBrands().take(limit)
        }
        val like = "%${trimmed.lowercase()}%"
        val normLike = "%${BanglaClinicalStrings.normalizeFullName(trimmed)}%"
        return queryBrands(
            db,
            """
            SELECT b.brand_id, b.brand_name, b.normalized_name, b.dosage_form, b.strength,
                   b.manufacturer, b.generic_id, b.unit_price_bdt,
                   g.generic_name, g.salt_components, g.drug_class,
                   g.bangla_purpose, g.bangla_warning, g.english_purpose, g.max_daily_mg
            FROM bd_brand b
            INNER JOIN generic_salt g ON b.generic_id = g.generic_id
            WHERE LOWER(b.brand_name) LIKE ?
               OR b.normalized_name LIKE ?
               OR LOWER(g.generic_name) LIKE ?
               OR LOWER(b.manufacturer) LIKE ?
            ORDER BY
                CASE WHEN b.normalized_name = ? THEN 0
                     WHEN LOWER(b.brand_name) LIKE ? THEN 1
                     ELSE 2 END,
                b.brand_name ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(
                like,
                normLike,
                like,
                like,
                BanglaClinicalStrings.normalizeFullName(trimmed),
                "${trimmed.lowercase()}%",
                limit.toString(),
            ),
        )
    }

    override fun findExactByNormalizedName(normalizedName: String): List<BdBrandRecord> {
        val db = helper.readableDatabase
        return queryBrands(
            db,
            """
            SELECT b.brand_id, b.brand_name, b.normalized_name, b.dosage_form, b.strength,
                   b.manufacturer, b.generic_id, b.unit_price_bdt,
                   g.generic_name, g.salt_components, g.drug_class,
                   g.bangla_purpose, g.bangla_warning, g.english_purpose, g.max_daily_mg
            FROM bd_brand b
            INNER JOIN generic_salt g ON b.generic_id = g.generic_id
            WHERE b.normalized_name = ?
            """.trimIndent(),
            arrayOf(normalizedName),
        )
    }

    override fun findGenericById(genericId: String): GenericSaltRecord? {
        val db = helper.readableDatabase
        return db.rawQuery(
            """
            SELECT generic_id, generic_name, salt_components, drug_class,
                   bangla_purpose, bangla_warning, english_purpose, max_daily_mg
            FROM generic_salt
            WHERE generic_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(genericId),
        ).use { c ->
            if (!c.moveToFirst()) return null
            GenericSaltRecord(
                genericId = c.getString(0),
                genericName = c.getString(1),
                saltComponents = c.getString(2).split('|').filter { it.isNotBlank() },
                drugClass = c.getString(3),
                banglaPurpose = c.getString(4),
                banglaWarning = c.getString(5),
                englishPurpose = c.getString(6),
                maxDailyMg = c.getInt(7),
            )
        }
    }

    override fun findInteractionsBetween(genericAId: String, genericBId: String): List<DrugInteractionRecord> {
        val db = helper.readableDatabase
        val results = mutableListOf<DrugInteractionRecord>()
        db.rawQuery(
            """
            SELECT interaction_id, generic_a_id, generic_b_id, severity,
                   bangla_warning, english_warning, mechanism
            FROM drug_interaction
            WHERE (generic_a_id = ? AND generic_b_id = ?)
               OR (generic_a_id = ? AND generic_b_id = ?)
            """.trimIndent(),
            arrayOf(genericAId, genericBId, genericBId, genericAId),
        ).use { c ->
            while (c.moveToNext()) {
                val sev = runCatching { InteractionSeverity.valueOf(c.getString(3)) }
                    .getOrDefault(InteractionSeverity.MODERATE)
                results += DrugInteractionRecord(
                    interactionId = c.getLong(0),
                    genericAId = c.getString(1),
                    genericBId = c.getString(2),
                    severity = sev,
                    banglaWarning = c.getString(4),
                    englishWarning = c.getString(5),
                    mechanism = c.getString(6),
                )
            }
        }
        return results
    }

    override fun getActiveSchedules(): List<MedicationScheduleItem> {
        val db = helper.readableDatabase
        val list = mutableListOf<MedicationScheduleItem>()
        db.rawQuery(
            """
            SELECT id, brand_name, generic_id, generic_name, strength, dosage_form,
                   morning_qty, noon_qty, night_qty, meal_instruction, duration_days,
                   is_continuous, bangla_tts_script, english_script, is_pharmacist_verified,
                   created_at_epoch_ms, is_active
            FROM active_schedule
            WHERE is_active = 1
            ORDER BY created_at_epoch_ms DESC
            """.trimIndent(),
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val meal = runCatching { MealInstruction.valueOf(c.getString(9)) }
                    .getOrDefault(MealInstruction.AFTER_MEAL)
                val durationDays = if (c.isNull(10)) null else c.getInt(10)
                list += MedicationScheduleItem(
                    id = c.getLong(0),
                    brandName = c.getString(1),
                    genericId = c.getString(2),
                    genericName = c.getString(3),
                    strength = c.getString(4),
                    dosageForm = c.getString(5),
                    morningQty = c.getInt(6),
                    noonQty = c.getInt(7),
                    nightQty = c.getInt(8),
                    mealInstruction = meal,
                    durationDays = durationDays,
                    isContinuous = c.getInt(11) == 1,
                    banglaTtsScript = c.getString(12),
                    englishScript = c.getString(13),
                    isPharmacistVerified = c.getInt(14) == 1,
                    createdAtEpochMs = c.getLong(15),
                    isActive = c.getInt(16) == 1,
                )
            }
        }
        return list
    }

    override fun insertSchedule(item: MedicationScheduleItem): Long {
        val db = helper.writableDatabase
        val cv = ContentValues().apply {
            put("brand_name", item.brandName)
            put("generic_id", item.genericId)
            put("generic_name", item.genericName)
            put("strength", item.strength)
            put("dosage_form", item.dosageForm)
            put("morning_qty", item.morningQty)
            put("noon_qty", item.noonQty)
            put("night_qty", item.nightQty)
            put("meal_instruction", item.mealInstruction.name)
            if (item.durationDays != null) put("duration_days", item.durationDays) else putNull("duration_days")
            put("is_continuous", if (item.isContinuous) 1 else 0)
            put("bangla_tts_script", item.banglaTtsScript)
            put("english_script", item.englishScript)
            put("is_pharmacist_verified", if (item.isPharmacistVerified) 1 else 0)
            put("created_at_epoch_ms", item.createdAtEpochMs)
            put("is_active", if (item.isActive) 1 else 0)
        }
        return db.insert("active_schedule", null, cv)
    }

    override fun deleteSchedule(scheduleId: Long) {
        val db = helper.writableDatabase
        db.delete("dose_log", "schedule_id = ?", arrayOf(scheduleId.toString()))
        db.delete("active_schedule", "id = ?", arrayOf(scheduleId.toString()))
    }

    override fun getTakenDoseKeys(dateKey: String): Set<String> {
        val db = helper.readableDatabase
        val keys = mutableSetOf<String>()
        db.rawQuery(
            "SELECT schedule_id, slot FROM dose_log WHERE date_key = ?",
            arrayOf(dateKey),
        ).use { c ->
            while (c.moveToNext()) {
                keys += "${c.getLong(0)}_${c.getString(1)}"
            }
        }
        return keys
    }

    override fun toggleDoseTaken(scheduleId: Long, dateKey: String, slot: DoseSlot, nowEpochMs: Long): Boolean {
        val db = helper.writableDatabase
        val exists = db.rawQuery(
            "SELECT id FROM dose_log WHERE schedule_id = ? AND date_key = ? AND slot = ?",
            arrayOf(scheduleId.toString(), dateKey, slot.name),
        ).use { it.moveToFirst() }

        return if (exists) {
            db.delete(
                "dose_log",
                "schedule_id = ? AND date_key = ? AND slot = ?",
                arrayOf(scheduleId.toString(), dateKey, slot.name),
            )
            false
        } else {
            val cv = ContentValues().apply {
                put("schedule_id", scheduleId)
                put("date_key", dateKey)
                put("slot", slot.name)
                put("taken_at_epoch_ms", nowEpochMs)
            }
            db.insertWithOnConflict("dose_log", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            true
        }
    }

    private fun queryBrands(
        db: SQLiteDatabase,
        sql: String,
        args: Array<String>?,
    ): List<BdBrandRecord> {
        val list = mutableListOf<BdBrandRecord>()
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val generic = GenericSaltRecord(
                    genericId = c.getString(6),
                    genericName = c.getString(8),
                    saltComponents = c.getString(9).split('|').filter { it.isNotBlank() },
                    drugClass = c.getString(10),
                    banglaPurpose = c.getString(11),
                    banglaWarning = c.getString(12),
                    englishPurpose = c.getString(13),
                    maxDailyMg = c.getInt(14),
                )
                list += BdBrandRecord(
                    brandId = c.getLong(0),
                    brandName = c.getString(1),
                    normalizedName = c.getString(2),
                    dosageForm = c.getString(3),
                    strength = c.getString(4),
                    manufacturer = c.getString(5),
                    genericId = c.getString(6),
                    unitPriceBdt = c.getDouble(7),
                    generic = generic,
                )
            }
        }
        return list
    }
}

/**
 * Pure Kotlin in-memory repository backed by BanglaPharmacologySeed for fast JVM unit tests.
 */
class InMemoryMedBhashaRepository : MedBhashaRepository {
    private val schedules = mutableListOf<MedicationScheduleItem>()
    private val doseKeys = mutableMapOf<String, MutableSet<String>>()
    private var nextId = 1L

    override fun getDatabaseStats(): DatabaseStats = DatabaseStats(
        brandCount = BanglaPharmacologySeed.brands.size,
        genericCount = BanglaPharmacologySeed.generics.size,
        interactionCount = BanglaPharmacologySeed.interactions.size,
        activeScheduleCount = schedules.count { it.isActive },
    )

    override fun getAllBrands(): List<BdBrandRecord> = BanglaPharmacologySeed.brands

    override fun getAllGenerics(): List<GenericSaltRecord> = BanglaPharmacologySeed.generics

    override fun searchBrands(query: String, limit: Int): List<BdBrandRecord> {
        val q = query.trim().lowercase()
        val norm = BanglaClinicalStrings.normalizeFullName(q)
        if (q.isEmpty()) return BanglaPharmacologySeed.brands.take(limit)
        return BanglaPharmacologySeed.brands.filter {
            it.brandName.lowercase().contains(q) ||
                it.normalizedName.contains(norm) ||
                it.generic.genericName.lowercase().contains(q) ||
                it.manufacturer.lowercase().contains(q)
        }.take(limit)
    }

    override fun findExactByNormalizedName(normalizedName: String): List<BdBrandRecord> =
        BanglaPharmacologySeed.brands.filter { it.normalizedName == normalizedName }

    override fun findGenericById(genericId: String): GenericSaltRecord? =
        BanglaPharmacologySeed.generics.firstOrNull { it.genericId == genericId }

    override fun findInteractionsBetween(genericAId: String, genericBId: String): List<DrugInteractionRecord> =
        BanglaPharmacologySeed.interactions.filter {
            (it.genericAId == genericAId && it.genericBId == genericBId) ||
                (it.genericAId == genericBId && it.genericBId == genericAId)
        }

    override fun getActiveSchedules(): List<MedicationScheduleItem> = schedules.filter { it.isActive }

    override fun insertSchedule(item: MedicationScheduleItem): Long {
        val assignedId = nextId++
        schedules.add(0, item.copy(id = assignedId))
        return assignedId
    }

    override fun deleteSchedule(scheduleId: Long) {
        schedules.removeAll { it.id == scheduleId }
    }

    override fun getTakenDoseKeys(dateKey: String): Set<String> =
        doseKeys[dateKey]?.toSet().orEmpty()

    override fun toggleDoseTaken(scheduleId: Long, dateKey: String, slot: DoseSlot, nowEpochMs: Long): Boolean {
        val set = doseKeys.getOrPut(dateKey) { mutableSetOf() }
        val key = "${scheduleId}_${slot.name}"
        return if (set.contains(key)) {
            set.remove(key)
            false
        } else {
            set.add(key)
            true
        }
    }
}
