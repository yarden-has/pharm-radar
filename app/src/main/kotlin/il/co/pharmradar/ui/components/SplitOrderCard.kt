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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.model.RequestedMedicationSummary
import il.co.pharmradar.domain.model.SplitPlan
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitOrderCard(
    splitPlan: SplitPlan,
    medications: List<RequestedMedicationSummary>,
    onSelectBranch: (String) -> Unit,
    onShowSplitOnMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val medLabelMap = medications.associate { it.id to it.label }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PharmColors.CoursePlumSoft),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (splitPlan.isComplete) {
                            "פיצול מומלץ ל-${splitPlan.stops.size} סניפים (אין סניף אחד עם הכל קרוב)"
                        } else {
                            "כיסוי מרבי ב-${splitPlan.stops.size} סניפים"
                        },
                        style = PharmTextStyles.Label.copy(
                            fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = PharmColors.InkPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "מכסה ${splitPlan.coveredMedicationIds.size} מתוך ${medications.size} תרופות · מסלול משוער ${
                            GeoUtils.formatDistanceHe(splitPlan.totalRouteMeters)
                        }",
                        style = PharmTextStyles.Label.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = PharmColors.InkMuted,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = onShowSplitOnMap,
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PharmColors.CoursePlum,
                        contentColor = PharmColors.SurfaceWhite,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "הצג מסלול במפה",
                        style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(PharmColors.SurfaceWhite)
                    .border(1.dp, PharmColors.CoursePlum, RoundedCornerShape(4.dp)),
            ) {
                splitPlan.stops.forEachIndexed { idx, stop ->
                    if (idx > 0) {
                        HorizontalDivider(color = PharmColors.CoursePlumDivider, thickness = 1.dp)
                    }
                    val branch = stop.branch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(PharmColors.CoursePlum)
                                    .clickable { onSelectBranch(branch.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = PharmTextStyles.Label.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = PharmColors.SurfaceWhite,
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = branch.name,
                                    style = PharmTextStyles.Body.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        textDecoration = TextDecoration.None,
                                    ),
                                    color = PharmColors.InkPrimary,
                                    modifier = Modifier.clickable { onSelectBranch(branch.id) },
                                )
                                val cityPart = if (branch.city.isNotBlank()) ", ${branch.city}" else ""
                                val openPart = when (branch.isOpen) {
                                    true -> " · פתוח${if (!branch.todayCloseTime.isNullOrBlank()) " עד ${branch.todayCloseTime}" else " עכשיו"}"
                                    false -> " · סגור עכשיו"
                                    null -> ""
                                }
                                Text(
                                    text = "${branch.address}$cityPart · ${GeoUtils.formatDistanceHe(branch.distanceMeters)}$openPart",
                                    style = PharmTextStyles.Label.copy(
                                        fontWeight = FontWeight.Normal,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = PharmColors.InkMuted,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    stop.pickupMedicationIds.forEach { medId ->
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(PharmColors.StockOkBg)
                                                .border(1.dp, PharmColors.StockOk, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = PharmColors.StockOk,
                                                modifier = Modifier.size(11.dp),
                                            )
                                            Text(
                                                text = medLabelMap[medId] ?: medId,
                                                style = PharmTextStyles.MicroLabel,
                                                color = PharmColors.StockOk,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = { IntentActions.openUrl(context, branch.wazeUrl) },
                                shape = RoundedCornerShape(4.dp),
                                color = PharmColors.PineDeep,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Navigation,
                                        contentDescription = null,
                                        tint = PharmColors.SurfaceWhite,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "Waze",
                                        style = PharmTextStyles.Label,
                                        color = PharmColors.SurfaceWhite,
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
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Phone,
                                            contentDescription = null,
                                            tint = PharmColors.PineDeep,
                                            modifier = Modifier.size(12.dp),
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

            if (splitPlan.uncoveredMedicationIds.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                val missingNames = splitPlan.uncoveredMedicationIds.joinToString(" · ") {
                    medLabelMap[it] ?: it
                }
                Text(
                    text = "לא נמצאו במלאי באף סניף קרוב: $missingNames",
                    style = PharmTextStyles.Label,
                    color = PharmColors.StockOut,
                )
            }
        }

        HorizontalDivider(color = PharmColors.CoursePlum, thickness = 2.dp)
    }
}
