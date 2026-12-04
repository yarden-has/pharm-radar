package il.co.pharmradar

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import il.co.pharmradar.data.PharmacyRepository
import il.co.pharmradar.data.local.CabinetStorage
import il.co.pharmradar.ui.PharmRadarScreen
import il.co.pharmradar.ui.PharmacyViewModel
import il.co.pharmradar.ui.theme.PharmRadarTheme
import org.osmdroid.config.Configuration
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: PharmacyViewModel by viewModels {
        PharmacyViewModel.Factory(
            repository = PharmacyRepository(),
            storage = CabinetStorage(applicationContext),
        )
    }

    private var gpsCancellationSignal: CancellationSignal? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchCurrentDeviceLocation()
        } else {
            viewModel.setGpsError("הרשאת המיקום נדחתה. בחרו עיר או כתובת ידנית.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize osmdroid configuration, user agent, and writable cache paths before rendering MapView
        val osmBaseDir = File(cacheDir, "osmdroid").apply { mkdirs() }
        val osmTileDir = File(osmBaseDir, "tiles").apply { mkdirs() }
        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE))
            userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = osmBaseDir
            osmdroidTileCache = osmTileDir
            isDebugMapTileDownloader = BuildConfig.DEBUG
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF163B2D.toInt()),
            navigationBarStyle = SystemBarStyle.light(0xFFFAFAF8.toInt(), 0xFFFAFAF8.toInt()),
        )

        setContent {
            PharmRadarTheme {
                PharmRadarScreen(
                    viewModel = viewModel,
                    onRequestGps = ::requestOrFetchLocation,
                )
            }
        }
    }

    override fun onDestroy() {
        gpsCancellationSignal?.cancel()
        super.onDestroy()
    }

    private fun requestOrFetchLocation() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            fetchCurrentDeviceLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchCurrentDeviceLocation() {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager == null || !LocationManagerCompat.isLocationEnabled(locationManager)) {
            viewModel.setGpsError("שירותי המיקום במכשיר כבויים. הפעילו GPS או בחרו עיר ידנית.")
            return
        }

        viewModel.setLocationLoading(true)
        gpsCancellationSignal?.cancel()
        val cancelSignal = CancellationSignal()
        gpsCancellationSignal = cancelSignal

        val provider = when {
            locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                LocationManager.FUSED_PROVIDER
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            else -> null
        }

        if (provider == null) {
            viewModel.setGpsError("לא נמצא ספק מיקום זמין במכשיר. בחרו עיר או כתובת ידנית.")
            return
        }

        LocationManagerCompat.getCurrentLocation(
            locationManager,
            provider,
            cancelSignal,
            ContextCompat.getMainExecutor(this),
        ) { location: Location? ->
            val resolved = location ?: runCatching {
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }.getOrNull()

            if (resolved != null) {
                viewModel.onGpsCoordinatesReceived(resolved.latitude, resolved.longitude)
            } else {
                viewModel.setGpsError("לא ניתן לזהות מיקום נוכחי. בחרו עיר או כתובת ידנית.")
            }
        }
    }
}
