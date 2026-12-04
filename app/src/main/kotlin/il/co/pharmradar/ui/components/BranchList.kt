package il.co.pharmradar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.RequestedMedicationSummary
import il.co.pharmradar.domain.model.SplitPlan
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@Composable
fun EmptyBranchesState(
    onlyAvailable: Boolean,
    onShowAllBranches: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (onlyAvailable) {
                "לא נמצאו סניפים עם מלאי זמין לתרופות שנבחרו בסינון הנוכחי."
            } else {
                "לא נמצאו סניפים באזור המבוקש."
            },
            style = PharmTextStyles.Body.copy(fontWeight = FontWeight.ExtraBold),
            color = PharmColors.InkPrimary,
            textAlign = TextAlign.Center,
        )

        if (onlyAvailable) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                onClick = onShowAllBranches,
                shape = RoundedCornerShape(4.dp),
                color = PharmColors.LegendSage,
                border = BorderStroke(1.dp, PharmColors.PineDeep),
            ) {
                Text(
                    text = "הצג גם סניפים שאזלו מהמלאי",
                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                    color = PharmColors.PineDeep,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

fun splitStopIndexMap(splitPlan: SplitPlan?): Map<String, Int> {
    if (splitPlan == null) return emptyMap()
    return splitPlan.stops.mapIndexed { idx, stop -> stop.branch.id to idx }.toMap()
}

@Composable
fun BranchRowItem(
    branch: BranchMultiAvailability,
    medications: List<RequestedMedicationSummary>,
    isSelected: Boolean,
    splitStopIndex: Int?,
    googleHoursConfigured: Boolean?,
    onSelect: () -> Unit,
) {
    BranchRow(
        branch = branch,
        medications = medications,
        isSelected = isSelected,
        splitStopIndex = splitStopIndex,
        googleHoursConfigured = googleHoursConfigured,
        onSelect = onSelect,
    )
}
