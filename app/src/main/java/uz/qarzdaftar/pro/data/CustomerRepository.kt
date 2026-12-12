package uz.qarzdaftar.pro.data

import kotlinx.coroutines.flow.Flow
import uz.qarzdaftar.pro.database.CustomerDao
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.CustomerGroupEntity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CustomerRepository @Inject constructor(private val dao: CustomerDao) {
    fun observeAll(): Flow<List<CustomerEntity>> = dao.observeAll()
    fun observeDeleted(): Flow<List<CustomerEntity>> = dao.observeDeleted()
    fun observe(id: Long): Flow<CustomerEntity?> = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun insert(c: CustomerEntity) = dao.insert(c)
    suspend fun update(c: CustomerEntity) = dao.update(c)

    fun groups(): Flow<List<CustomerGroupEntity>> = dao.observeGroups()
    suspend fun groupIdFor(name: String): Long? {
        val n = name.trim()
        if (n.isEmpty()) return null
        dao.groupByName(n)?.let { return it.id }
        val id = dao.insertGroup(CustomerGroupEntity(name = n))
        return if (id > 0) id else dao.groupByName(n)?.id
    }
    suspend fun deleteGroup(id: Long) = dao.deleteGroup(id)
}
