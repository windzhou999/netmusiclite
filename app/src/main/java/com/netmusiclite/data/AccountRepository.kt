package com.netmusiclite.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

 
data class AccountSnapshot(
    val detail: UserDetail?,
    val vipExpireAt: Long?,
    val growth: MusicGateway.VipGrowth?,
    val signedToday: Boolean?,
    val maxScore: MusicGateway.VipMaxScore?,
)

object AccountRepository {
    suspend fun snapshot(uid: Long): AccountSnapshot {
        if (uid <= 0L) return AccountSnapshot(null, null, null, null, null)
        return coroutineScope {
            val detail = async { runCatching { MusicGateway.userDetail(uid) }.getOrNull() }
            val expire = async { runCatching { MusicGateway.vipExpire(uid) }.getOrNull() }
            val growth = async { runCatching { MusicGateway.vipGrowth() }.getOrNull() }
            val signed = async { runCatching { MusicGateway.vipCheckInState()?.signedToday }.getOrNull() }
            val score = async { runCatching { MusicGateway.vipMaxScore() }.getOrNull() }
            AccountSnapshot(detail.await(), expire.await(), growth.await(), signed.await(), score.await())
        }
    }

    suspend fun userDetail(uid: Long): UserDetail? = MusicGateway.userDetail(uid)
    suspend fun checkIn(): MusicGateway.VipSignResult = MusicGateway.vipCheckIn()
    suspend fun claimAll(): MusicGateway.VipSignResult = MusicGateway.vipClaimAll()
}
