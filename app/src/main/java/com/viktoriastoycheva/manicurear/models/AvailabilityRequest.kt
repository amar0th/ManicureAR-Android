package com.viktoriastoycheva.manicurear.models

import com.google.gson.annotations.SerializedName

data class AvailabilityRequest(
    @SerializedName("manicuristId") val manicuristId: Long,
    @SerializedName("startTime") val startTime: String,
    @SerializedName("endTime") val endTime: String
)
