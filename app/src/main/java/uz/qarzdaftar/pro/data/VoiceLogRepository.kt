package uz.qarzdaftar.pro.data

import uz.qarzdaftar.pro.database.VoiceCommandEntity
import uz.qarzdaftar.pro.database.VoiceDao
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceLogRepository @Inject constructor(private val dao: VoiceDao) {
    fun recent() = dao.observeRecent()
    suspend fun log(text: String, intent: String, result: String) =
        dao.insert(VoiceCommandEntity(text = text, intent = intent, result = result))
}
