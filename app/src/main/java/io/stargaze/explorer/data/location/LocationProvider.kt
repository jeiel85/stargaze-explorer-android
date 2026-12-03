package io.stargaze.explorer.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
)

object LocationProvider {

    private const val TAG = "LocationProvider"
    private const val GEOCODE_TIMEOUT_MS = 10_000L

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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "getCurrentLocation failed, falling back to lastLocation", e)
            null
        } ?: try {
            client.lastLocation.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "lastLocation failed", e)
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
                // GeocodeListener.onError has an empty default implementation. With the
                // single-lambda form a geocoder failure (offline, service error) never resumes
                // the continuation and the caller hangs forever, leaving isResolvingLocation
                // stuck at true. Handle onError explicitly and bound the wait with a timeout.
                withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull()?.let(::formatAddress))
                            }

                            override fun onError(errorMessage: String?) {
                                Log.w(TAG, "Reverse geocoding failed: $errorMessage")
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(lat, lng, 1)
                addresses?.firstOrNull()?.let(::formatAddress)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Reverse geocoding failed", e)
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
