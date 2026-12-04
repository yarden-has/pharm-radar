package il.co.pharmradar.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.SplitPlan
import il.co.pharmradar.domain.model.UserLocation
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private fun createUserPinDrawable(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (22f * density).roundToInt().coerceAtLeast(22)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f
    val radius = sizePx / 2f - 2f * density

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF163B2D.toInt()
        style = Paint.Style.FILL
    }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFAFAF8.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    canvas.drawCircle(center, center, radius, fillPaint)
    canvas.drawCircle(center, center, radius, ringPaint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun createControlMarkerDrawable(
    context: Context,
    number: Int,
    chain: PharmacyChain,
    highlighted: Boolean,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val dpSize = if (highlighted) 32f else 26f
    val sizePx = (dpSize * density).roundToInt().coerceAtLeast(26)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f
    val strokePx = 2.5f * density
    val radius = sizePx / 2f - strokePx

    val chainColor = if (chain == PharmacyChain.SUPER_PHARM) {
        0xFF0D7A66.toInt()
    } else {
        0xFF1D4ED8.toInt()
    }
    val bgColor = if (highlighted) 0xFF8E1F6B.toInt() else 0xFFFFFFFF.toInt()
    val fgColor = if (highlighted) 0xFFFFFFFF.toInt() else chainColor
    val borderColor = if (highlighted) 0xFF163B2D.toInt() else chainColor

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = strokePx
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fgColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = (if (highlighted) 13f else 11.5f) * density
    }

    canvas.drawCircle(center, center, radius, fillPaint)
    canvas.drawCircle(center, center, radius, borderPaint)

    val textY = center - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(number.toString(), center, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

internal data class MapLatLng(
    val lat: Double,
    val lng: Double,
)

internal fun isValidMapCoordinate(lat: Double, lng: Double): Boolean =
    lat.isFinite() &&
        lng.isFinite() &&
        lat in -85.0..85.0 &&
        lng in -180.0..180.0 &&
        !(lat == 0.0 && lng == 0.0)

internal fun selectCameraTargetPoints(
    location: UserLocation,
    branches: List<BranchMultiAvailability>,
    splitPlan: SplitPlan?,
    showSplitRoute: Boolean,
    maxNonStopBranches: Int = 15,
): List<MapLatLng> {
    val points = mutableListOf<MapLatLng>()
    if (isValidMapCoordinate(location.lat, location.lng)) {
        points.add(MapLatLng(location.lat, location.lng))
    }

    if (showSplitRoute && splitPlan != null && splitPlan.stops.isNotEmpty()) {
        for (stop in splitPlan.stops) {
            if (isValidMapCoordinate(stop.branch.lat, stop.branch.lng)) {
                points.add(MapLatLng(stop.branch.lat, stop.branch.lng))
            }
        }
        return points
    }

    val splitIds = splitPlan?.stops?.mapTo(mutableSetOf()) { it.branch.id }.orEmpty()
    val stopBranches = mutableListOf<MapLatLng>()
    val nonStopBranches = mutableListOf<MapLatLng>()

    for (branch in branches) {
        if (!isValidMapCoordinate(branch.lat, branch.lng)) continue
        val pt = MapLatLng(branch.lat, branch.lng)
        if (branch.id in splitIds) {
            stopBranches.add(pt)
        } else if (nonStopBranches.size < maxNonStopBranches) {
            nonStopBranches.add(pt)
        }
    }

    points.addAll(stopBranches)
    points.addAll(nonStopBranches)
    return points
}

internal fun hasNonDegenerateSpan(points: List<MapLatLng>): Boolean {
    if (points.size <= 1) return false
    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLng = Double.POSITIVE_INFINITY
    var maxLng = Double.NEGATIVE_INFINITY
    for (p in points) {
        if (p.lat < minLat) minLat = p.lat
        if (p.lat > maxLat) maxLat = p.lat
        if (p.lng < minLng) minLng = p.lng
        if (p.lng > maxLng) maxLng = p.lng
    }
    return (maxLat - minLat) > 1e-4 || (maxLng - minLng) > 1e-4
}

@Composable
fun PharmacyMapView(
    location: UserLocation,
    branches: List<BranchMultiAvailability>,
    selectedBranchId: String?,
    splitPlan: SplitPlan?,
    showSplitRoute: Boolean,
    onSelectBranch: (String) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnSelectBranch by rememberUpdatedState(onSelectBranch)

    var lastSelectedAnimated by remember { mutableStateOf<String?>(null) }
    var lastCameraKey by remember { mutableStateOf<Any?>(null) }

    val selectedBranch = remember(branches, selectedBranchId) {
        branches.firstOrNull { it.id == selectedBranchId }
    }

    val isDisposed = remember(context) { AtomicBoolean(false) }
    val mapView = remember(context) {
        object : MapView(context) {
            override fun dispatchDraw(canvas: Canvas) {
                // Clamp canvas strictly to view bounds so osmdroid tiles cannot bleed over sibling Compose UI
                val saveCount = canvas.save()
                canvas.clipRect(0, 0, width, height)
                super.dispatchDraw(canvas)
                canvas.restoreToCount(saveCount)
            }
        }.apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            outlineProvider = ViewOutlineProvider.BOUNDS
            clipToOutline = true
            clipChildren = true
            clipToPadding = true
            setBackgroundColor(0xFFFAFAF8.toInt())
            // Prevent temporary window detaches in Compose from tearing down tile threads or MapViewRepository
            setDestroyMode(false)
            setTileSource(TileSourceFactory.MAPNIK)
            setUseDataConnection(true)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            minZoomLevel = 4.0
            maxZoomLevel = 19.0
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            controller.setZoom(13.5)
            if (isValidMapCoordinate(location.lat, location.lng)) {
                controller.setCenter(GeoPoint(location.lat, location.lng))
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposed.set(true)
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    Box(modifier = modifier.clipToBounds()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                factory = { mapView },
                update = { view ->
                    if (isDisposed.get()) return@AndroidView

                    view.overlays.clear()

                    // Orienteering course dashed purple polyline for split route
                    if (splitPlan != null && splitPlan.stops.size >= 2) {
                        val routePoints = buildList {
                            if (isValidMapCoordinate(location.lat, location.lng)) {
                                add(GeoPoint(location.lat, location.lng))
                            }
                            splitPlan.stops.forEach { stop ->
                                if (isValidMapCoordinate(stop.branch.lat, stop.branch.lng)) {
                                    add(GeoPoint(stop.branch.lat, stop.branch.lng))
                                }
                            }
                        }
                        if (routePoints.size >= 2) {
                            val density = context.resources.displayMetrics.density
                            val routeLine = Polyline(view).apply {
                                setPoints(routePoints)
                                outlinePaint.color = 0xE68E1F6B.toInt()
                                outlinePaint.strokeWidth = 3.5f * density
                                outlinePaint.pathEffect = DashPathEffect(
                                    floatArrayOf(7f * density, 6f * density),
                                    0f,
                                )
                            }
                            view.overlays.add(routeLine)
                        }
                    }

                    // User location marker
                    if (isValidMapCoordinate(location.lat, location.lng)) {
                        val userMarker = Marker(view).apply {
                            position = GeoPoint(location.lat, location.lng)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = createUserPinDrawable(context)
                            setInfoWindow(null)
                            title = "המיקום שנבחר: ${location.label}"
                        }
                        view.overlays.add(userMarker)
                    }

                    val splitIndexById = splitPlan?.stops
                        ?.mapIndexed { idx, s -> s.branch.id to idx }
                        ?.toMap()
                        .orEmpty()

                    var selectedPoint: GeoPoint? = null

                    // Render non-selected branches first, then highlighted/selected on top
                    val orderedBranches = branches.sortedBy { b ->
                        val isStop = splitIndexById.containsKey(b.id)
                        val isSel = b.id == selectedBranchId
                        when {
                            isSel -> 3
                            isStop -> 2
                            b.isFullMatch -> 1
                            else -> 0
                        }
                    }

                    for (branch in orderedBranches) {
                        if (!isValidMapCoordinate(branch.lat, branch.lng)) continue
                        val splitIdx = splitIndexById[branch.id]
                        val isStop = splitIdx != null
                        val isSelected = branch.id == selectedBranchId
                        val num = if (splitIdx != null) splitIdx + 1 else branch.controlNumber
                        val pt = GeoPoint(branch.lat, branch.lng)

                        if (isSelected) {
                            selectedPoint = pt
                        }

                        val marker = Marker(view).apply {
                            position = pt
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = createControlMarkerDrawable(
                                context = context,
                                number = num,
                                chain = branch.chain,
                                highlighted = isStop || isSelected,
                            )
                            setInfoWindow(null)
                            setOnMarkerClickListener { _, _ ->
                                currentOnSelectBranch(branch.id)
                                true
                            }
                        }
                        view.overlays.add(marker)
                    }

                    view.invalidate()

                    val targetPoints = selectCameraTargetPoints(
                        location = location,
                        branches = branches,
                        splitPlan = splitPlan,
                        showSplitRoute = showSplitRoute,
                    )
                    val cameraKey = Triple(location, targetPoints, showSplitRoute)

                    if (selectedBranchId != null && selectedBranchId != lastSelectedAnimated && selectedPoint != null) {
                        lastSelectedAnimated = selectedBranchId
                        view.doOnLayout {
                            if (isDisposed.get()) return@doOnLayout
                            if (view.zoomLevelDouble < 14.5) {
                                view.controller.setZoom(14.5)
                            }
                            view.controller.animateTo(selectedPoint)
                        }
                    } else if (selectedBranchId == null) {
                        lastSelectedAnimated = null
                        if (cameraKey != lastCameraKey) {
                            lastCameraKey = cameraKey
                            view.doOnLayout {
                                if (isDisposed.get()) return@doOnLayout
                                if (hasNonDegenerateSpan(targetPoints) && view.width > 0 && view.height > 0) {
                                    val box = BoundingBox.fromGeoPoints(
                                        targetPoints.map { GeoPoint(it.lat, it.lng) },
                                    )
                                    view.zoomToBoundingBox(box, true, 90, 15.5, 400L)
                                } else if (isValidMapCoordinate(location.lat, location.lng)) {
                                    view.controller.setZoom(13.5)
                                    view.controller.setCenter(GeoPoint(location.lat, location.lng))
                                }
                            }
                        }
                    }
                },
            )
        }

        // Compact map legend overlay (top-start)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(PharmColors.SurfaceWhite.copy(alpha = 0.94f))
                .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MapKeyChip(color = PharmColors.ChainSuperPharm, label = "סופר-פארם")
            MapKeyChip(color = PharmColors.ChainMaccabi, label = "מכבי פארם")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(PharmColors.CoursePlum),
                )
                Text(
                    text = "מסלול / נבחר",
                    style = PharmTextStyles.MicroBadge,
                    color = PharmColors.InkPrimary,
                )
            }
        }

        // Selected branch floating summary card at bottom of map
        if (selectedBranch != null) {
            val chainColor = if (selectedBranch.chain == PharmacyChain.SUPER_PHARM) {
                PharmColors.ChainSuperPharm
            } else {
                PharmColors.ChainMaccabi
            }
            val chainLabel = if (selectedBranch.chain == PharmacyChain.SUPER_PHARM) {
                "סופר-פארם"
            } else {
                "מכבי פארם"
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = RoundedCornerShape(6.dp),
                color = PharmColors.SurfaceWhite,
                border = BorderStroke(1.5.dp, PharmColors.PineDeep),
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$chainLabel · ${selectedBranch.availableCount} מתוך ${selectedBranch.requestedCount} במלאי",
                                style = PharmTextStyles.MicroLabel.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = chainColor,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = selectedBranch.name,
                                style = PharmTextStyles.Title,
                                color = PharmColors.InkPrimary,
                            )
                            Text(
                                text = "${selectedBranch.address} · ${GeoUtils.formatDistanceHe(selectedBranch.distanceMeters)}",
                                style = PharmTextStyles.Label.copy(
                                    fontWeight = FontWeight.Normal,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = PharmColors.InkMuted,
                            )
                        }
                        Surface(
                            onClick = onClearSelection,
                            shape = RoundedCornerShape(4.dp),
                            color = PharmColors.SurfaceWhite,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "סגור כרטיס סניף",
                                tint = PharmColors.InkMuted,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(18.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = { IntentActions.openUrl(context, selectedBranch.wazeUrl) },
                            shape = RoundedCornerShape(4.dp),
                            color = PharmColors.PineDeep,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Navigation,
                                    contentDescription = null,
                                    tint = PharmColors.SurfaceWhite,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "ניווט Waze",
                                    style = PharmTextStyles.Label,
                                    color = PharmColors.SurfaceWhite,
                                )
                            }
                        }

                        Surface(
                            onClick = { IntentActions.openUrl(context, selectedBranch.googleMapsUrl) },
                            shape = RoundedCornerShape(4.dp),
                            color = PharmColors.SurfaceWhite,
                            border = BorderStroke(1.dp, PharmColors.HairlineStrong),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = PharmColors.InkPrimary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "מפות",
                                    style = PharmTextStyles.Label,
                                    color = PharmColors.InkPrimary,
                                )
                            }
                        }

                        if (!selectedBranch.phone.isNullOrBlank()) {
                            Surface(
                                onClick = { IntentActions.dialPhone(context, selectedBranch.phone) },
                                shape = RoundedCornerShape(4.dp),
                                color = PharmColors.SurfaceWhite,
                                border = BorderStroke(1.dp, PharmColors.PineDeep),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Phone,
                                        contentDescription = null,
                                        tint = PharmColors.PineDeep,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "חיוג",
                                        style = PharmTextStyles.Label,
                                        color = PharmColors.PineDeep,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapKeyChip(
    color: androidx.compose.ui.graphics.Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = PharmTextStyles.MicroBadge,
            color = PharmColors.InkPrimary,
        )
    }
}
