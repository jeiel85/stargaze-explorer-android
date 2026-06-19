package io.stargaze.explorer.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
)

object LocationProvider {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): ResolvedLocation? {
        if (!hasLocationPermission(context)) return null

        val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
        val priority = if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val location: Location? = try {
            val request = CurrentLocationRequest.Builder()
                .setPriority(priority)
                .setMaxUpdateAgeMillis(60_000L)
                .build()
            client.getCurrentLocation(request, null).await()
        } catch (_: Throwable) {
            null
        } ?: try {
            client.lastLocation.await()
        } catch (_: Throwable) {
            null
        }

        location ?: return null

        val displayName = reverseGeocode(context, location.latitude, location.longitude)
            ?: defaultLabel(location.latitude, location.longitude)

        return ResolvedLocation(location.latitude, location.longitude, displayName)
    }

    private suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val geocoder = Geocoder(context, Locale.KOREAN)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { addresses ->
                        cont.resume(addresses.firstOrNull()?.let(::formatAddress))
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(lat, lng, 1)
                addresses?.firstOrNull()?.let(::formatAddress)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun formatAddress(address: android.location.Address): String {
        val admin = address.adminArea?.takeIf { it.isNotBlank() }
        val locality = address.locality?.takeIf { it.isNotBlank() }
        val subLocality = address.subLocality?.takeIf { it.isNotBlank() }
        val thoroughfare = address.thoroughfare?.takeIf { it.isNotBlank() }

        val coarse = listOfNotNull(admin, locality).distinct().joinToString(" ")
        val fine = subLocality ?: thoroughfare

        return when {
            coarse.isNotBlank() && fine != null -> "$coarse $fine"
            coarse.isNotBlank() -> coarse
            fine != null -> fine
            else -> address.getAddressLine(0).orEmpty().ifBlank { "" }
        }.ifBlank { "" }.ifEmpty { defaultLabel(address.latitude, address.longitude) }
    }

    private fun defaultLabel(lat: Double, lng: Double): String =
        String.format(Locale.KOREAN, "위도 %.3f, 경도 %.3f", lat, lng)
}
