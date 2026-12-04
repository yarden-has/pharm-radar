package il.co.pharmradar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import il.co.pharmradar.domain.model.ChainSearchErrors
import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.SavedMedication
import il.co.pharmradar.domain.model.UnifiedMedicationMatch
import il.co.pharmradar.ui.ManualOverride
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrictMedicationSheet(
    open: Boolean,
    editingMed: SavedMedication?,
    query: String,
    loading: Boolean,
    searchError: String?,
    chainErrors: ChainSearchErrors,
    unified: List<UnifiedMedicationMatch>,
    spAll: List<MedicationCandidate>,
    macAll: List<MedicationCandidate>,
    manualOverrides: Map<String, ManualOverride>,
    addedKeys: Set<String>,
    onQueryChange: (String) -> Unit,
    onManualMacSelect: (itemKey: String, macId: String?) -> Unit,
    onManualSpSelect: (itemKey: String, spId: String?) -> Unit,
    onAddMatch: (UnifiedMedicationMatch) -> Unit,
    onClose: () -> Unit,
) {
    if (!open) return

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                color = PharmColors.SurfaceWhite,
                contentColor = PharmColors.InkPrimary,
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (editingMed != null) "עדכון תרופה: ${editingMed.label}" else "הוספת תרופה לסל",
                    style = PharmTextStyles.Title,
                    color = PharmColors.PineDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onClose,
                    shape = RoundedCornerShape(4.dp),
                    color = PharmColors.SurfaceWhite,
                    border = BorderStroke(1.dp, PharmColors.HairlineStrong),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = PharmColors.InkMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "סגור",
                            style = PharmTextStyles.Label,
                            color = PharmColors.InkMuted,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search input
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(PharmColors.MapCanvas)
                    .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = PharmColors.InkMuted,
                    modifier = Modifier.size(17.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "חפש שם תרופה בעברית או באנגלית (אקמול, נורופן, Humalog vial 10ml)...",
                            style = PharmTextStyles.Body,
                            color = PharmColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = PharmTextStyles.Body.copy(color = PharmColors.InkPrimary),
                        cursorBrush = SolidColor(PharmColors.CoursePlum),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = PharmColors.PineDeep,
                    )
                } else if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "נקה חיפוש",
                        tint = PharmColors.InkMuted,
                        modifier = Modifier
                            .size(17.dp)
                            .clickable { onQueryChange("") },
                    )
                }
            }

            if (!searchError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(PharmColors.StockOutBg)
                        .border(1.dp, PharmColors.StockOutBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = searchError,
                        style = PharmTextStyles.Label,
                        color = PharmColors.StockOut,
                    )
                }
            }

            if (!chainErrors.superPharm.isNullOrBlank() || !chainErrors.maccabi.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                val hasPartial = unified.isNotEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (hasPartial) PharmColors.StockLowBg else PharmColors.SurfaceWhite)
                        .border(
                            width = if (hasPartial) 1.dp else 0.dp,
                            color = if (hasPartial) PharmColors.StockLowBorder else PharmColors.SurfaceWhite,
                            shape = RoundedCornerShape(4.dp),
                        )
                        .padding(
                            horizontal = if (hasPartial) 10.dp else 0.dp,
                            vertical = if (hasPartial) 6.dp else 2.dp,
                        ),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!chainErrors.superPharm.isNullOrBlank()) {
                            Text(
                                text = "סופר-פארם: ${chainErrors.superPharm}",
                                style = PharmTextStyles.Label.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasPartial) PharmColors.StockLowTextAlt else PharmColors.StockOut,
                            )
                        }
                        if (!chainErrors.maccabi.isNullOrBlank()) {
                            Text(
                                text = "מכבי פארם: ${chainErrors.maccabi}",
                                style = PharmTextStyles.Label.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasPartial) PharmColors.StockLowTextAlt else PharmColors.StockOut,
                            )
                        }
                    }
                }
            }

            if (unified.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PharmColors.MapCanvas)
                        .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp)),
                ) {
                    items(unified, key = { it.key }) { item ->
                        val isAdded = item.key in addedKeys
                        val override = manualOverrides[item.key] ?: ManualOverride()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = PharmTextStyles.Body.copy(fontWeight = FontWeight.Bold),
                                        color = PharmColors.InkPrimary,
                                    )

                                    if (!item.autoMatched) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        if (item.superPharm != null && item.maccabi == null) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = "סופר-פארם: ${item.superPharm.name}",
                                                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.SemiBold),
                                                    color = PharmColors.ChainSuperPharm,
                                                )
                                                Text(
                                                    text = "· מכבי פארם: לא הותאם אוטומטית",
                                                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.Normal),
                                                    color = PharmColors.StockLow,
                                                )
                                                if (macAll.isNotEmpty()) {
                                                    ManualLinkDropdown(
                                                        placeholder = "קשר ידנית למכבי פארם (אופציונלי)",
                                                        selectedId = override.macId,
                                                        candidates = macAll.take(8),
                                                        onSelect = { onManualMacSelect(item.key, it) },
                                                    )
                                                }
                                            }
                                        } else if (item.maccabi != null && item.superPharm == null) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                CompositionLocalProvider(
                                                    LocalLayoutDirection provides LayoutDirection.Ltr,
                                                ) {
                                                    Text(
                                                        text = "מכבי פארם: ${item.maccabi.name}",
                                                        style = PharmTextStyles.Label.copy(fontWeight = FontWeight.SemiBold),
                                                        color = PharmColors.ChainMaccabi,
                                                    )
                                                }
                                                Text(
                                                    text = "· סופר-פארם: לא הותאם אוטומטית",
                                                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.Normal),
                                                    color = PharmColors.StockLow,
                                                )
                                                if (spAll.isNotEmpty()) {
                                                    ManualLinkDropdown(
                                                        placeholder = "קשר ידנית לסופר-פארם (אופציונלי)",
                                                        selectedId = override.spId,
                                                        candidates = spAll.take(8),
                                                        onSelect = { onManualSpSelect(item.key, it) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = { onAddMatch(item) },
                                    shape = RoundedCornerShape(4.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isAdded) PharmColors.StockOkBg else PharmColors.CoursePlum,
                                        contentColor = if (isAdded) PharmColors.StockOk else PharmColors.SurfaceWhite,
                                    ),
                                    border = if (isAdded) BorderStroke(1.dp, PharmColors.StockOk) else null,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isAdded) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(
                                        text = if (isAdded) "נוסף לסל" else "הוסף לסל",
                                        style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = PharmColors.Hairline, thickness = 1.dp)
                    }
                }
            } else if (!loading && query.trim().length >= 2 && searchError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "לא נמצאו תרופות תואמות עבור \"${query.trim()}\". נסו איות אחר בעברית או באנגלית.",
                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.Medium),
                    color = PharmColors.InkMuted,
                )
            }
                }
            }
        }
    }
}

@Composable
private fun ManualLinkDropdown(
    placeholder: String,
    selectedId: String?,
    candidates: List<MedicationCandidate>,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = candidates.firstOrNull { it.id == selectedId }?.name

    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(4.dp),
            color = PharmColors.SurfaceWhite,
            border = BorderStroke(1.dp, PharmColors.HairlineStrong),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = selectedName ?: placeholder,
                    style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.Medium),
                    color = PharmColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = PharmColors.InkMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = PharmColors.SurfaceWhite,
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = placeholder,
                        style = PharmTextStyles.Label,
                        color = PharmColors.InkMuted,
                    )
                },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            candidates.forEach { cand ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = cand.name,
                            style = PharmTextStyles.Label,
                            color = PharmColors.InkPrimary,
                        )
                    },
                    onClick = {
                        onSelect(cand.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
