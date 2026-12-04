package il.co.pharmradar.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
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

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var lastSelectedAnimated by remember { mutableStateOf<String?>(null) }

    val selectedBranch = remember(branches, selectedBranchId) {
        branches.firstOrNull { it.id == selectedBranchId }
    }

    DisposableEffect(lifecycleOwner, mapViewRef) {
        val mapView = mapViewRef
        if (mapView == null) {
            return@DisposableEffect onDispose {}
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true
                    controller.setZoom(13.5)
                    controller.setCenter(GeoPoint(location.lat, location.lng))
                    mapViewRef = this
                }
            },
            update = { mapView ->
                mapView.overlays.clear()

                // Orienteering course dashed purple polyline for split route
                if (splitPlan != null && splitPlan.stops.size >= 2) {
                    val density = context.resources.displayMetrics.density
                    val routeLine = Polyline(mapView).apply {
                        setPoints(
                            listOf(GeoPoint(location.lat, location.lng)) +
                                splitPlan.stops.map { GeoPoint(it.branch.lat, it.branch.lng) },
                        )
                        outlinePaint.color = 0xE68E1F6B.toInt()
                        outlinePaint.strokeWidth = 3.5f * density
                        outlinePaint.pathEffect = DashPathEffect(
                            floatArrayOf(7f * density, 6f * density),
                            0f,
                        )
                    }
                    mapView.overlays.add(routeLine)
                }

                // User location marker
                val userMarker = Marker(mapView).apply {
                    position = GeoPoint(location.lat, location.lng)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createUserPinDrawable(context)
                    title = "המיקום שנבחר: ${location.label}"
                }
                mapView.overlays.add(userMarker)

                val splitIndexById = splitPlan?.stops
                    ?.mapIndexed { idx, s -> s.branch.id to idx }
                    ?.toMap()
                    .orEmpty()

                val boundsPoints = mutableListOf(GeoPoint(location.lat, location.lng))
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
                    val splitIdx = splitIndexById[branch.id]
                    val isStop = splitIdx != null
                    val isSelected = branch.id == selectedBranchId
                    val num = if (splitIdx != null) splitIdx + 1 else branch.controlNumber
                    val pt = GeoPoint(branch.lat, branch.lng)

                    if (isSelected) {
                        selectedPoint = pt
                    }

                    val marker = Marker(mapView).apply {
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
                    mapView.overlays.add(marker)

                    if (isStop || boundsPoints.size < 16) {
                        boundsPoints.add(pt)
                    }
                }

                mapView.invalidate()

                if (selectedBranchId != null && selectedBranchId != lastSelectedAnimated && selectedPoint != null) {
                    lastSelectedAnimated = selectedBranchId
                    mapView.post {
                        if (mapView.zoomLevelDouble < 14.5) {
                            mapView.controller.setZoom(14.5)
                        }
                        mapView.controller.animateTo(selectedPoint)
                    }
                } else if (selectedBranchId == null) {
                    lastSelectedAnimated = null
                    val targetPoints = if (showSplitRoute && splitPlan != null && splitPlan.stops.isNotEmpty()) {
                        listOf(GeoPoint(location.lat, location.lng)) +
                            splitPlan.stops.map { GeoPoint(it.branch.lat, it.branch.lng) }
                    } else {
                        boundsPoints
                    }

                    mapView.post {
                        if (targetPoints.size > 1 && mapView.width > 0 && mapView.height > 0) {
                            val box = BoundingBox.fromGeoPoints(targetPoints)
                            mapView.zoomToBoundingBox(box, true, 90, 15.5, 400L)
                        } else {
                            mapView.controller.setZoom(13.5)
                            mapView.controller.setCenter(GeoPoint(location.lat, location.lng))
                        }
                    }
                }
            },
        )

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
