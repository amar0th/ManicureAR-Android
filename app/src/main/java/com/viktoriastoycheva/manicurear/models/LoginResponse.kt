package com.viktoriastoycheva.manicurear.models

import com.google.gson.annotations.SerializedName

data class LoginResponse(
    @SerializedName("token") val token: String,
    @SerializedName("userId") val userId: Long,
    @SerializedName("role") val role: String,
    @SerializedName("firstName") val firstName: String
)
