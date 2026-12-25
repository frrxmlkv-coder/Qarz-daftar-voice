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
    /** Har bir migratsiya o'z maqsad versiyasi sxemasiga mos kelishi kerak (keyingi ALTER'lar jadvalni o'zgartirishi mumkin). */
    @Test fun migrationMatchesExportedSchema() {
        val steps = listOf(
            2 to AppDatabase.MIGRATION_1_2_SQL, 3 to AppDatabase.MIGRATION_2_3_SQL,
            4 to AppDatabase.MIGRATION_3_4_SQL, 5 to AppDatabase.MIGRATION_4_5_SQL,
        )
        val tableRe = Regex("CREATE TABLE IF NOT EXISTS `([a-z_]+)`")
        val indexRe = Regex("ON `([a-z_]+)`")
        steps.forEach { (version, sqls) ->
            val f = File("schemas/uz.qarzdaftar.pro.database.AppDatabase/$version.json")
            assertTrue("Sxema fayli topilmadi: ${f.absolutePath}", f.exists())
            val json = f.readText()
            // ALTER (ustun qo'shish) natijasi sxemada CREATE ichida bo'ladi – uni MigrationDataTest tekshiradi
            sqls.filter { !it.startsWith("ALTER") }.forEach { sql ->
                val expected = if (sql.startsWith("CREATE TABLE")) {
                    val t = tableRe.find(sql)!!.groupValues[1]
                    sql.replaceFirst("`$t`", "`\${TABLE_NAME}`")
                } else {
                    val t = indexRe.find(sql)!!.groupValues[1]
                    sql.replace("ON `$t`", "ON `\${TABLE_NAME}`")
                }
                assertTrue("v$version sxemasida yo'q yoki farq qiladi:\n$expected", json.contains(expected))
            }
        }
    }
}
