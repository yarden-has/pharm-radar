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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import il.co.pharmradar.domain.model.ChainFetchState
import il.co.pharmradar.domain.model.ChainStatus
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.ui.ChainFilter
import il.co.pharmradar.ui.ViewMode
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MapLegendStrip(
    chainFilter: ChainFilter,
    onChainFilterChange: (ChainFilter) -> Unit,
    onlyAvailable: Boolean,
    onToggleOnlyAvailable: () -> Unit,
    mobileView: ViewMode,
    onMobileViewChange: (ViewMode) -> Unit,
    showMobileSwitcher: Boolean,
    chainStates: Map<PharmacyChain, ChainFetchState>?,
    fullMatchCount: Int,
    partialCount: Int,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spState = chainStates?.get(PharmacyChain.SUPER_PHARM)
    val macState = chainStates?.get(PharmacyChain.MACCABI)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PharmColors.LegendSage),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        onClick = onToggleOnlyAvailable,
                        shape = RoundedCornerShape(4.dp),
                        color = if (onlyAvailable) PharmColors.PineDeep else PharmColors.SurfaceWhite,
                        border = BorderStroke(
                            1.dp,
                            if (onlyAvailable) PharmColors.PineDeep else PharmColors.HairlineStrong,
                        ),
                    ) {
                        Text(
                            text = if (onlyAvailable) "זמינים במלאי בלבד ✓" else "כל הסניפים",
                            style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (onlyAvailable) PharmColors.MapCanvas else PharmColors.InkPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }

                    // Chain Segmented Control
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.SurfaceWhite)
                            .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val options = listOf(
                            ChainFilter.ALL to "הכל",
                            ChainFilter.SUPER_PHARM to "סופר-פארם",
                            ChainFilter.MACCABI to "מכבי פארם",
                        )
                        options.forEachIndexed { idx, (valKey, label) ->
                            if (idx > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(22.dp)
                                        .background(PharmColors.Hairline),
                                )
                            }
                            val selected = chainFilter == valKey
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (selected) PharmColors.CoursePlum else PharmColors.SurfaceWhite,
                                    )
                                    .clickable { onChainFilterChange(valKey) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = PharmTextStyles.Label,
                                    color = if (selected) PharmColors.SurfaceWhite else PharmColors.InkPrimary,
                                )
                            }
                        }
                    }
                }

                if (showMobileSwitcher) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.SurfaceWhite)
                            .border(1.dp, PharmColors.PineDeep, RoundedCornerShape(4.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    if (mobileView == ViewMode.LIST) PharmColors.PineDeep else PharmColors.SurfaceWhite,
                                )
                                .clickable { onMobileViewChange(ViewMode.LIST) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = null,
                                tint = if (mobileView == ViewMode.LIST) PharmColors.SurfaceWhite else PharmColors.PineDeep,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "רשימה",
                                style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (mobileView == ViewMode.LIST) PharmColors.SurfaceWhite else PharmColors.PineDeep,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .background(
                                    if (mobileView == ViewMode.MAP) PharmColors.CoursePlum else PharmColors.SurfaceWhite,
                                )
                                .clickable { onMobileViewChange(ViewMode.MAP) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Map,
                                contentDescription = null,
                                tint = if (mobileView == ViewMode.MAP) PharmColors.SurfaceWhite else PharmColors.PineDeep,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "מפה",
                                style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (mobileView == ViewMode.MAP) PharmColors.SurfaceWhite else PharmColors.PineDeep,
                            )
                        }
                    }
                } else {
                    // Wide tablet legend
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LegendDot(color = PharmColors.ChainSuperPharm, label = "סופר-פארם")
                        LegendDot(color = PharmColors.ChainMaccabi, label = "מכבי פארם")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(PharmColors.SurfaceWhite)
                                    .border(2.dp, PharmColors.CoursePlum, CircleShape),
                            )
                            Text(
                                text = "תחנת פיצול / נבחר",
                                style = PharmTextStyles.MicroLabel,
                                color = PharmColors.PineDeep,
                            )
                        }
                        if (chainStates != null) {
                            Text(
                                text = "($fullMatchCount מלא · $partialCount חלקי)",
                                style = PharmTextStyles.MicroLabel.copy(fontFeatureSettings = "tnum"),
                                color = PharmColors.InkMuted,
                            )
                        }
                    }
                }
            }

            if (chainStates != null) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val spText = if (spState?.status == ChainStatus.OK) {
                        "${spState.branchCount} סניפים קרובים נבדקו"
                    } else {
                        spState?.errorMessage ?: "לא נבדק"
                    }
                    Text(
                        text = "סופר-פארם: $spText",
                        style = PharmTextStyles.MicroLabel.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (spState?.status == ChainStatus.ERROR) PharmColors.StockOut else PharmColors.InkMuted,
                    )

                    val macText = if (macState?.status == ChainStatus.OK) {
                        val citySuffix = if (!macState.cityResolved.isNullOrBlank()) {
                            " (${macState.cityResolved})"
                        } else {
                            ""
                        }
                        "${macState.branchCount} סניפים$citySuffix"
                    } else {
                        macState?.errorMessage ?: "לא נבדק"
                    }
                    Text(
                        text = "מכבי פארם: $macText",
                        style = PharmTextStyles.MicroLabel.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (macState?.status == ChainStatus.ERROR) PharmColors.StockOut else PharmColors.InkMuted,
                    )

                    if (spState?.status == ChainStatus.ERROR || macState?.status == ChainStatus.ERROR) {
                        Row(
                            modifier = Modifier.clickable(onClick = onRetry),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = PharmColors.StockOut,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "נסה שוב",
                                style = PharmTextStyles.MicroLabel.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    textDecoration = TextDecoration.Underline,
                                ),
                                color = PharmColors.StockOut,
                            )
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = PharmColors.StockOut,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = PharmColors.HairlineStrong, thickness = 1.dp)
    }
}

@Composable
private fun LegendDot(
    color: androidx.compose.ui.graphics.Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = PharmTextStyles.MicroLabel,
            color = PharmColors.PineDeep,
        )
    }
}
