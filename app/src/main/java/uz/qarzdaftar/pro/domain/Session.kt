package uz.qarzdaftar.pro.domain

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.qarzdaftar.pro.domain.model.Perm
import uz.qarzdaftar.pro.domain.model.Role
import uz.qarzdaftar.pro.domain.usecase.ValidationException

/** Hozir ilovada kim ishlayapti. [staffId] null – egasi. */
data class Actor(val staffId: Long?, val name: String, val role: Role) {
    val isOwner get() = staffId == null
    fun can(p: Perm) = p in role.perms
}

/**
 * Joriy foydalanuvchi. PIN bilan kirilganda o'rnatiladi; xodim PIN-i bilan kirilsa – o'sha xodim.
 * Huquqlar ham interfeysda (menyu yashiriladi), ham amallarning o'zida ([require]) tekshiriladi.
 */
object Session {
    val OWNER = Actor(null, "", Role.OWNER)

    private val _current = MutableStateFlow(OWNER)
    val current: StateFlow<Actor> = _current.asStateFlow()

    private val _lock = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** "Chiqish" – ilovani darhol qulflash so'rovi. */
    val lockRequests = _lock.asSharedFlow()

    fun set(a: Actor) { _current.value = a }
    fun reset() { _current.value = OWNER }
    fun can(p: Perm) = _current.value.can(p)
    fun requestLock() { _lock.tryEmit(Unit) }

    /** Audit va savdoda ko'rsatiladigan ism (egasi uchun bo'sh). */
    val actorName get() = _current.value.name

    fun require(p: Perm) {
        if (!can(p)) throw ValidationException("Ruxsat yo'q: ${p.label}. Egasi yoki menejer bajarishi kerak")
    }
}
