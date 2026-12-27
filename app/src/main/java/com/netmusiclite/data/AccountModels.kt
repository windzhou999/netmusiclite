package com.netmusiclite.data

import androidx.compose.runtime.Immutable

 
data class LoginAttempt(
    val ok: Boolean,
    val code: Int,
    val message: String,
     
    val cookie: String? = null,
     
    val userId: Long = 0L,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val vipType: Int = 0,
)

@Immutable
data class AccountDevice(
    val key: String,
    val name: String,
    val region: String?,
    val lastActiveTime: Long,
    val current: Boolean,
    val os: String?,
)

@Immutable
data class AccountAuthorization(
    val clientId: String,
    val name: String,
    val description: String?,
)

@Immutable
data class AccountBinding(
    val type: Int,
    val displayName: String,
)

 
@Immutable
data class AccountSecuritySummary(
    val phone: String? = null,
    val phoneBound: Boolean = false,
    val protectionEnabled: Boolean? = null,
    val devices: List<AccountDevice> = emptyList(),
    val authorizations: List<AccountAuthorization> = emptyList(),
    val bindings: List<AccountBinding> = emptyList(),
    val errors: List<String> = emptyList(),
)