package il.co.pharmradar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.RequestedMedicationSummary
import il.co.pharmradar.domain.model.StockStatus
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

private data class ChipStyle(
    val border: Color,
    val bg: Color,
    val fg: Color,
    val label: String,
    val icon: ImageVector,
    val strikeThrough: Boolean = false,
)

private fun getChipStyle(status: StockStatus, unmapped: Boolean): ChipStyle {
    if (unmapped) {
        return ChipStyle(
            border = PharmColors.Hairline,
            bg = PharmColors.MapCanvas,
            fg = PharmColors.InkMuted,
            label = "לא ממופה ברשת",
            icon = Icons.Filled.Remove,
        )
    }
    return when (status) {
        StockStatus.IN_STOCK -> ChipStyle(
            border = PharmColors.StockOk,
            bg = PharmColors.StockOkBg,
            fg = PharmColors.StockOk,
            label = "במלאי",
            icon = Icons.Filled.Check,
        )
        StockStatus.LOW_STOCK -> ChipStyle(
            border = PharmColors.StockLow,
            bg = PharmColors.StockLowBg,
            fg = PharmColors.StockLow,
            label = "מלאי מוגבל",
            icon = Icons.Filled.WarningAmber,
        )
        StockStatus.OUT_OF_STOCK, StockStatus.NOT_CARRIED -> ChipStyle(
            border = PharmColors.StockOutBorder,
            bg = PharmColors.StockOutBg,
            fg = PharmColors.StockOut,
            label = "אזל",
            icon = Icons.Filled.Close,
            strikeThrough = true,
        )
        StockStatus.UNKNOWN -> ChipStyle(
            border = PharmColors.Hairline,
            bg = PharmColors.MapCanvas,
            fg = PharmColors.InkMuted,
            label = "לא ידוע",
            icon = Icons.Filled.Remove,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BranchRow(
    branch: BranchMultiAvailability,
    medications: List<RequestedMedicationSummary>,
    isSelected: Boolean,
    splitStopIndex: Int?,
    googleHoursConfigured: Boolean?,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSubstitutes by remember(branch.id) { mutableStateOf(false) }
    var showHours by remember(branch.id) { mutableStateOf(false) }

    val hoursLines = remember(branch.openingHoursLines, branch.openingHours) {
        when {
            branch.openingHoursLines.isNotEmpty() -> branch.openingHoursLines
            !branch.openingHours.isNullOrBlank() ->
                branch.openingHours.split(" · ").filter { it.isNotBlank() }
            else -> emptyList()
        }
    }

    val allSubstitutes = remember(branch.items, medications) {
        branch.items.entries.mapNotNull { (medId, item) ->
            if (item.substitutes.isEmpty()) return@mapNotNull null
            val medLabel = medications.firstOrNull { it.id == medId }?.label ?: medId
            medLabel to item.substitutes
        }
    }

    val badgeNumber = if (splitStopIndex != null) splitStopIndex + 1 else branch.controlNumber
    val badgeActive = splitStopIndex != null || isSelected

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isSelected) PharmColors.CoursePlumSoft else PharmColors.MapCanvas)
            .clickable(onClick = onSelect),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // ISOM Orienteering Control Circle (28dp)
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (badgeActive) PharmColors.CoursePlum else PharmColors.SurfaceWhite)
                    .border(2.dp, PharmColors.CoursePlum, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$badgeNumber",
                    style = PharmTextStyles.Label.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (badgeActive) PharmColors.SurfaceWhite else PharmColors.CoursePlum,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Chain badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (branch.chain == PharmacyChain.SUPER_PHARM) {
                                            PharmColors.ChainSuperPharm
                                        } else {
                                            PharmColors.ChainMaccabi
                                        },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (branch.chain == PharmacyChain.SUPER_PHARM) {
                                        "סופר-פארם"
                                    } else {
                                        "מכבי פארם"
                                    },
                                    style = PharmTextStyles.MicroLabel,
                                    color = PharmColors.SurfaceWhite,
                                )
                            }

                            // Available count
                            Text(
                                text = "${branch.availableCount} מתוך ${branch.requestedCount} במלאי",
                                style = PharmTextStyles.MicroLabel.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = when {
                                    branch.isFullMatch -> PharmColors.StockOk
                                    branch.availableCount > 0 -> PharmColors.StockLow
                                    else -> PharmColors.StockOut
                                },
                                modifier = Modifier.padding(top = 2.dp),
                            )

                            // Expandable Open/Closed Hours Pill
                            val hoursBg = when (branch.isOpen) {
                                true -> PharmColors.StockOkBg
                                false -> PharmColors.StockOutBg
                                null -> PharmColors.LegendSage
                            }
                            val hoursBorder = when (branch.isOpen) {
                                true -> PharmColors.StockOk
                                false -> PharmColors.StockOutBorder
                                null -> PharmColors.HairlineStrong
                            }
                            val hoursFg = when (branch.isOpen) {
                                true -> PharmColors.StockOk
                                false -> PharmColors.StockOut
                                null -> PharmColors.PineDeep
                            }
                            val hoursLabel = when (branch.isOpen) {
                                true -> "פתוח עכשיו${if (!branch.todayCloseTime.isNullOrBlank()) " · עד ${branch.todayCloseTime}" else ""}"
                                false -> "סגור עכשיו"
                                null -> "שעות פתיחה"
                            }

                            Surface(
                                onClick = { showHours = !showHours },
                                shape = RoundedCornerShape(4.dp),
                                color = hoursBg,
                                border = BorderStroke(1.dp, hoursBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccessTime,
                                        contentDescription = null,
                                        tint = hoursFg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = hoursLabel,
                                        style = PharmTextStyles.MicroLabel.copy(fontFeatureSettings = "tnum"),
                                        color = hoursFg,
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = hoursFg,
                                        modifier = Modifier
                                            .size(12.dp)
                                            .rotate(if (showHours) 180f else 0f),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = branch.name,
                            style = PharmTextStyles.Title.copy(fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp)),
                            color = PharmColors.InkPrimary,
                        )

                        val citySuffix = if (branch.city.isNotBlank()) ", ${branch.city}" else ""
                        Text(
                            text = "${branch.address}$citySuffix",
                            style = PharmTextStyles.Label.copy(fontWeight = FontWeight.Normal),
                            color = PharmColors.InkMuted,
                        )
                    }

                    Text(
                        text = GeoUtils.formatDistanceHe(branch.distanceMeters),
                        style = PharmTextStyles.Metric,
                        color = PharmColors.PineDeep,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Per-medication status chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    medications.forEach { med ->
                        val item = branch.items[med.id]
                        val status = item?.status ?: StockStatus.UNKNOWN
                        val style = getChipStyle(status, item?.unmapped == true)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(style.bg)
                                .border(1.dp, style.border, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = style.icon,
                                contentDescription = null,
                                tint = style.fg,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = med.label,
                                style = PharmTextStyles.MicroLabel.copy(
                                    textDecoration = if (style.strikeThrough) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                color = style.fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 170.dp),
                            )
                            Text(
                                text = "· ${style.label}",
                                style = PharmTextStyles.MicroLabel.copy(
                                    textDecoration = if (style.strikeThrough) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                color = style.fg.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                if (showHours) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.LegendSage)
                            .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "שעות פתיחה",
                                style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                                color = PharmColors.PineDeep,
                            )
                            if (!branch.todayCloseTime.isNullOrBlank()) {
                                Text(
                                    text = "שעת סגירה היום: ${branch.todayCloseTime}",
                                    style = PharmTextStyles.MicroLabel.copy(fontFeatureSettings = "tnum"),
                                    color = PharmColors.InkMuted,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (hoursLines.isNotEmpty()) {
                            hoursLines.forEachIndexed { idx, line ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = PharmColors.Hairline,
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                                val sepIdx = line.indexOf(':')
                                if (sepIdx > 0) {
                                    val day = line.substring(0, sepIdx).trim()
                                    val hrs = line.substring(sepIdx + 1).trim()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = day,
                                            style = PharmTextStyles.Label,
                                            color = PharmColors.PineDeep,
                                        )
                                        CompositionLocalProvider(
                                            LocalLayoutDirection provides LayoutDirection.Ltr,
                                        ) {
                                            Text(
                                                text = hrs,
                                                style = PharmTextStyles.Label.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = PharmColors.InkPrimary,
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = line,
                                        style = PharmTextStyles.Label.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = PharmColors.InkPrimary,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "לא פורסמו שעות פתיחה מפורטות לסניף זה.",
                                style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.Normal),
                                color = PharmColors.InkMuted,
                            )
                        }

                        if (!branch.openingHoursExact) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = PharmColors.HairlineStrong, thickness = 1.dp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (googleHoursConfigured == false) {
                                    "להצגת שעות מדויקות מ-Google Maps בתוך האפליקציה יש להגדיר GOOGLE_MAPS_API_KEY."
                                } else {
                                    "ב-API הציבורי של מכבי פארם מוצגות משמרות בלבד; לא נמצאו שעות מדויקות נוספות לסניף זה."
                                },
                                style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.Normal),
                                color = PharmColors.InkMuted,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Actions: Waze, Google Maps, Phone, Substitutes
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        onClick = { IntentActions.openUrl(context, branch.wazeUrl) },
                        shape = RoundedCornerShape(4.dp),
                        color = PharmColors.PineDeep,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                                text = "Waze",
                                style = PharmTextStyles.Label,
                                color = PharmColors.SurfaceWhite,
                            )
                        }
                    }

                    Surface(
                        onClick = { IntentActions.openUrl(context, branch.googleMapsUrl) },
                        shape = RoundedCornerShape(4.dp),
                        color = PharmColors.SurfaceWhite,
                        border = BorderStroke(1.dp, PharmColors.HairlineStrong),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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

                    if (!branch.phone.isNullOrBlank()) {
                        Surface(
                            onClick = { IntentActions.dialPhone(context, branch.phone) },
                            shape = RoundedCornerShape(4.dp),
                            color = PharmColors.SurfaceWhite,
                            border = BorderStroke(1.dp, PharmColors.PineDeep),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                                    text = branch.phone,
                                    style = PharmTextStyles.Label.copy(fontFeatureSettings = "tnum"),
                                    color = PharmColors.PineDeep,
                                )
                            }
                        }
                    }

                    if (allSubstitutes.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clickable { showSubstitutes = !showSubstitutes }
                                .padding(horizontal = 4.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "חלופות זמינות במכבי",
                                style = PharmTextStyles.Label,
                                color = PharmColors.CoursePlum,
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                tint = PharmColors.CoursePlum,
                                modifier = Modifier
                                    .size(14.dp)
                                    .rotate(if (showSubstitutes) 180f else 0f),
                            )
                        }
                    }
                }

                if (showSubstitutes && allSubstitutes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.LegendSage)
                            .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        allSubstitutes.forEach { (medLabel, subs) ->
                            Column {
                                Text(
                                    text = "חלופות עבור $medLabel:",
                                    style = PharmTextStyles.Label,
                                    color = PharmColors.PineDeep,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides LayoutDirection.Ltr,
                                ) {
                                    subs.take(5).forEach { sub ->
                                        Text(
                                            text = "• ${sub.name} (Largo ${sub.largoCode})",
                                            style = PharmTextStyles.MicroLabel.copy(
                                                fontWeight = FontWeight.Normal,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = PharmColors.InkPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = PharmColors.Hairline, thickness = 1.dp)
    }
}
