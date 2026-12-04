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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import il.co.pharmradar.domain.model.UserLocation
import il.co.pharmradar.ui.PharmacyUiState
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LocationPickerSheet(
    open: Boolean,
    addressQuery: String,
    predictions: List<UserLocation>,
    locationLoading: Boolean,
    gpsError: String?,
    onQueryChange: (String) -> Unit,
    onRequestGps: () -> Unit,
    onSelectLocation: (UserLocation) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!open) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PharmColors.SurfaceWhite,
        contentColor = PharmColors.InkPrimary,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "בחירת אזור חיפוש",
                    style = PharmTextStyles.Title,
                    color = PharmColors.PineDeep,
                )
                Surface(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(4.dp),
                    color = PharmColors.SurfaceWhite,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "סגור חלון מיקום",
                        tint = PharmColors.InkMuted,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                onClick = { if (!locationLoading) onRequestGps() },
                shape = RoundedCornerShape(4.dp),
                color = PharmColors.LegendSage,
                border = BorderStroke(1.dp, PharmColors.PineDeep),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (locationLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = PharmColors.PineDeep,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = null,
                            tint = PharmColors.PineDeep,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (locationLoading) "מאתר מיקום..." else "השתמש במיקום הנוכחי (GPS)",
                        style = PharmTextStyles.Label,
                        color = PharmColors.PineDeep,
                    )
                }
            }

            if (!gpsError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(PharmColors.StockOutBg)
                        .border(1.dp, PharmColors.StockOutBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = gpsError,
                        style = PharmTextStyles.Label.copy(fontWeight = FontWeight.Medium),
                        color = PharmColors.StockOut,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Address search input
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(PharmColors.MapCanvas)
                    .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = PharmColors.InkMuted,
                    modifier = Modifier.size(16.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (addressQuery.isEmpty()) {
                        Text(
                            text = "הקלד רחוב או עיר בישראל...",
                            style = PharmTextStyles.Body,
                            color = PharmColors.InkMuted,
                        )
                    }
                    BasicTextField(
                        value = addressQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = PharmTextStyles.Body.copy(color = PharmColors.InkPrimary),
                        cursorBrush = SolidColor(PharmColors.CoursePlum),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (predictions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.dp, PharmColors.Hairline, RoundedCornerShape(4.dp)),
                ) {
                    items(predictions, key = { "${it.label}-${it.lat}-${it.lng}" }) { pred ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLocation(pred) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = pred.label,
                                style = PharmTextStyles.Label.copy(fontWeight = FontWeight.Medium),
                                color = PharmColors.InkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = pred.cityName,
                                style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.Normal),
                                color = PharmColors.InkMuted,
                            )
                        }
                        HorizontalDivider(color = PharmColors.Hairline, thickness = 1.dp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = PharmColors.Hairline, thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "ערים מרכזיות:",
                style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.SemiBold),
                color = PharmColors.InkMuted,
            )
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PharmacyUiState.QUICK_CITIES.forEach { city ->
                    Surface(
                        onClick = { onSelectLocation(city) },
                        shape = RoundedCornerShape(4.dp),
                        color = PharmColors.MapCanvas,
                        border = BorderStroke(1.dp, PharmColors.HairlineStrong),
                    ) {
                        Text(
                            text = city.label,
                            style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.SemiBold),
                            color = PharmColors.PineDeep,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
