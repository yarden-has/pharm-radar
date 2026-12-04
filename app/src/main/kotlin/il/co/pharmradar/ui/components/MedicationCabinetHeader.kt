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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import il.co.pharmradar.domain.model.SavedMedication
import il.co.pharmradar.domain.model.UserLocation
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicationCabinetHeader(
    location: UserLocation,
    onOpenLocationPicker: () -> Unit,
    cabinet: List<SavedMedication>,
    onToggleMedication: (String) -> Unit,
    onEditMedication: (SavedMedication) -> Unit,
    onRemoveMedication: (String) -> Unit,
    onOpenAddDrawer: () -> Unit,
    onCheckAvailability: () -> Unit,
    isChecking: Boolean,
    isDrawerOpen: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeCount = cabinet.count { it.active }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PharmColors.PineDeep)
            .statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // Top bar: Brand + Location Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BrandMark(size = 28.dp)
                    Text(
                        text = "פארם-רדאר",
                        style = PharmTextStyles.Headline,
                        color = PharmColors.MapCanvas,
                    )
                }

                Surface(
                    onClick = onOpenLocationPicker,
                    shape = RoundedCornerShape(4.dp),
                    color = PharmColors.PineElevated,
                    border = BorderStroke(1.dp, PharmColors.PineButtonBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = PharmColors.PineInkMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = location.label,
                            style = PharmTextStyles.Label.copy(fontWeight = FontWeight.SemiBold),
                            color = PharmColors.MapCanvas,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 160.dp),
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "בחר מיקום",
                            tint = PharmColors.PineInkMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Saved personal medication cabinet chips + Add + Check Availability CTA
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                cabinet.forEach { med ->
                    MedicationChip(
                        med = med,
                        onToggle = { onToggleMedication(med.id) },
                        onEdit = { onEditMedication(med) },
                        onRemove = { onRemoveMedication(med.id) },
                    )
                }

                Surface(
                    onClick = onOpenAddDrawer,
                    shape = RoundedCornerShape(4.dp),
                    color = if (isDrawerOpen) PharmColors.CoursePlum else PharmColors.PineDeep,
                    border = BorderStroke(
                        1.dp,
                        if (isDrawerOpen) PharmColors.MapCanvas else PharmColors.PineInkMuted,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = if (isDrawerOpen) PharmColors.SurfaceWhite else PharmColors.MapCanvas,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "הוסף תרופה",
                            style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isDrawerOpen) PharmColors.SurfaceWhite else PharmColors.MapCanvas,
                        )
                    }
                }

                Button(
                    onClick = onCheckAvailability,
                    enabled = activeCount > 0 && !isChecking,
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PharmColors.CoursePlum,
                        contentColor = PharmColors.SurfaceWhite,
                        disabledContainerColor = PharmColors.CoursePlum.copy(alpha = 0.5f),
                        disabledContentColor = PharmColors.SurfaceWhite.copy(alpha = 0.7f),
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isChecking -> "בודק מלאי חי..."
                            activeCount > 0 -> "בדוק מלאי ($activeCount)"
                            else -> "בחר תרופה לבדיקה"
                        },
                        style = PharmTextStyles.Label.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(PharmColors.PineBorder),
        )
    }
}

@Composable
private fun MedicationChip(
    med: SavedMedication,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val hasWarning = med.superPharm == null && med.maccabi == null
    val bgColor = if (med.active) PharmColors.MapCanvas else PharmColors.PineElevated
    val borderColor = if (med.active) PharmColors.MapCanvas else PharmColors.PineButtonBorder
    val dividerColor = if (med.active) PharmColors.Hairline else PharmColors.PineButtonBorder

    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(4.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (med.active) PharmColors.CoursePlum else PharmColors.PineElevated)
                    .border(
                        width = 1.dp,
                        color = if (med.active) PharmColors.CoursePlum else PharmColors.PineInkMuted,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (med.active) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = PharmColors.SurfaceWhite,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }

            Text(
                text = med.label,
                style = PharmTextStyles.Label,
                color = if (med.active) PharmColors.InkPrimary else PharmColors.PineInkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 155.dp),
            )

            if (hasWarning) {
                Text(
                    text = "(לא ממופה)",
                    style = PharmTextStyles.MicroBadge,
                    color = PharmColors.StockOut,
                )
            }
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(20.dp)
                .background(dividerColor),
        )

        Box(
            modifier = Modifier
                .clickable(onClick = onEdit)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "ערוך התאמת תרופה ${med.label}",
                tint = if (med.active) PharmColors.InkMuted else PharmColors.PineInkMuted,
                modifier = Modifier.size(13.dp),
            )
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(20.dp)
                .background(dividerColor),
        )

        Box(
            modifier = Modifier
                .clickable(onClick = onRemove)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "הסר ${med.label}",
                tint = if (med.active) PharmColors.StockOut else PharmColors.PineInkMuted,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
