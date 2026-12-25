package uz.qarzdaftar.pro

import org.junit.Assert.assertTrue
import org.junit.Test
import uz.qarzdaftar.pro.database.AppDatabase
import java.io.File

/**
 * 1→2 va 2→3 migratsiya SQL'i Room yaratgan sxemaga (schemas/.../2.json) aynan mos kelishini tekshiradi.
 * Mos kelmasa, eski foydalanuvchilarda ilova ochilmay qoladi – shuning uchun majburiy test.
 */
class MigrationSchemaTest {
    @Test fun migrationMatchesExportedSchema() {
        val f = File("schemas/uz.qarzdaftar.pro.database.AppDatabase/5.json")
        assertTrue("Sxema fayli topilmadi: ${f.absolutePath}", f.exists())
        val json = f.readText()
        val tableRe = Regex("CREATE TABLE IF NOT EXISTS `([a-z_]+)`")
        val indexRe = Regex("ON `([a-z_]+)`")
        (AppDatabase.MIGRATION_1_2_SQL + AppDatabase.MIGRATION_2_3_SQL + AppDatabase.MIGRATION_3_4_SQL + AppDatabase.MIGRATION_4_5_SQL)
            .filter { !it.startsWith("ALTER") } // ustun qo'shish sxemada CREATE ichida bo'ladi – MigrationDataTest tekshiradi
            .forEach { sql ->
            val expected = if (sql.startsWith("CREATE TABLE")) {
                val t = tableRe.find(sql)!!.groupValues[1]
                sql.replaceFirst("`$t`", "`\${TABLE_NAME}`")
            } else {
                val t = indexRe.find(sql)!!.groupValues[1]
                sql.replace("ON `$t`", "ON `\${TABLE_NAME}`")
            }
            assertTrue("Sxemada yo'q yoki farq qiladi:\n$expected", json.contains(expected))
        }
    }
}
