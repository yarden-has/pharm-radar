package il.co.pharmradar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import il.co.pharmradar.ui.components.BranchRowItem
import il.co.pharmradar.ui.components.EmptyBranchesState
import il.co.pharmradar.ui.components.LocationPickerSheet
import il.co.pharmradar.ui.components.MapLegendStrip
import il.co.pharmradar.ui.components.MedicationCabinetHeader
import il.co.pharmradar.ui.components.PharmacyMapView
import il.co.pharmradar.ui.components.SplitOrderCard
import il.co.pharmradar.ui.components.StrictMedicationSheet
import il.co.pharmradar.ui.components.splitStopIndexMap
import il.co.pharmradar.ui.theme.PharmColors
import il.co.pharmradar.ui.theme.PharmTextStyles

@Composable
fun PharmRadarScreen(
    viewModel: PharmacyViewModel,
    onRequestGps: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filteredBranches = remember(state.availability, state.chainFilter, state.onlyAvailable) {
        state.filteredBranches
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PharmColors.MapCanvas),
    ) {
        MedicationCabinetHeader(
            location = state.location,
            onOpenLocationPicker = viewModel::openLocationPicker,
            cabinet = state.cabinet,
            onToggleMedication = viewModel::toggleMedication,
            onEditMedication = viewModel::openEditDrawer,
            onRemoveMedication = viewModel::removeMedication,
            onOpenAddDrawer = viewModel::openAddDrawer,
            onCheckAvailability = viewModel::checkAvailability,
            isChecking = state.checking,
            isDrawerOpen = state.drawerOpen,
            modifier = Modifier.zIndex(1f),
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val isWideTablet = maxWidth >= 840.dp

            Column(modifier = Modifier.fillMaxSize()) {
                MapLegendStrip(
                    chainFilter = state.chainFilter,
                    onChainFilterChange = viewModel::setChainFilter,
                    onlyAvailable = state.onlyAvailable,
                    onToggleOnlyAvailable = viewModel::toggleOnlyAvailable,
                    mobileView = state.mobileView,
                    onMobileViewChange = viewModel::setMobileView,
                    showMobileSwitcher = !isWideTablet,
                    chainStates = state.availability?.chainStates,
                    fullMatchCount = state.availability?.fullMatchBranches?.size ?: 0,
                    partialCount = state.availability?.partialMatchBranches?.size ?: 0,
                    onRetry = viewModel::checkAvailability,
                    modifier = Modifier.zIndex(1f),
                )

                if (!state.apiError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PharmColors.StockOutBg)
                            .border(0.dp, PharmColors.StockOutBorder)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.apiError!!,
                            style = PharmTextStyles.Label,
                            color = PharmColors.StockOut,
                            textAlign = TextAlign.Center,
                        )
                    }
                    HorizontalDivider(color = PharmColors.StockOutBorder, thickness = 1.dp)
                }

                if (isWideTablet) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        BranchResultsPane(
                            state = state,
                            filteredBranches = filteredBranches,
                            onSelectBranch = { viewModel.selectBranch(it) },
                            onShowBranchOnMap = { viewModel.showBranchOnMap(it) },
                            onShowSplitOnMap = { viewModel.showSplitRouteOnMap() },
                            onShowAllBranches = { viewModel.showAllBranches() },
                            onOpenAddDrawer = { viewModel.openAddDrawer() },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(PharmColors.HairlineStrong),
                        )

                        PharmacyMapView(
                            location = state.location,
                            branches = filteredBranches,
                            selectedBranchId = state.selectedBranchId,
                            splitPlan = state.availability?.recommendedSplit,
                            showSplitRoute = state.showSplitRoute,
                            onSelectBranch = { viewModel.selectBranch(it) },
                            onClearSelection = { viewModel.selectBranch(null) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                } else {
                    if (state.mobileView == ViewMode.LIST) {
                        BranchResultsPane(
                            state = state,
                            filteredBranches = filteredBranches,
                            onSelectBranch = { viewModel.selectBranch(it) },
                            onShowBranchOnMap = { viewModel.showBranchOnMap(it) },
                            onShowSplitOnMap = { viewModel.showSplitRouteOnMap() },
                            onShowAllBranches = { viewModel.showAllBranches() },
                            onOpenAddDrawer = { viewModel.openAddDrawer() },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    } else {
                        PharmacyMapView(
                            location = state.location,
                            branches = filteredBranches,
                            selectedBranchId = state.selectedBranchId,
                            splitPlan = state.availability?.recommendedSplit,
                            showSplitRoute = state.showSplitRoute,
                            onSelectBranch = { viewModel.selectBranch(it) },
                            onClearSelection = { viewModel.selectBranch(null) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Honest footer
        HorizontalDivider(
            color = PharmColors.HairlineStrong,
            thickness = 1.dp,
            modifier = Modifier.zIndex(1f),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(1f)
                .background(PharmColors.LegendSage)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "נתוני המלאי נשלפים בזמן אמת ב-פארם-רדאר ישירות ממערכות סופר-פארם ומכבי פארם ללא שמירה בשרת; התרופות שלך שמורות במכשיר בלבד. מומלץ לוודא טלפונית מול בית המרקחת לפני ההגעה.",
                style = PharmTextStyles.MicroLabel.copy(fontWeight = FontWeight.Medium),
                color = PharmColors.InkMuted,
                textAlign = TextAlign.Center,
            )
        }
    }

    StrictMedicationSheet(
        open = state.drawerOpen,
        editingMed = state.editingMed,
        query = state.searchQuery,
        loading = state.searchLoading,
        searchError = state.searchError,
        chainErrors = state.searchChainErrors,
        unified = state.unifiedMatches,
        spAll = state.spAll,
        macAll = state.macAll,
        manualOverrides = state.manualOverrides,
        addedKeys = state.addedKeys,
        onQueryChange = viewModel::onSearchQueryChange,
        onManualMacSelect = viewModel::setManualMacOverride,
        onManualSpSelect = viewModel::setManualSpOverride,
        onAddMatch = viewModel::addOrUpdateFromMatch,
        onClose = viewModel::closeDrawer,
    )

    LocationPickerSheet(
        open = state.locationPickerOpen,
        addressQuery = state.addressQuery,
        predictions = state.predictions,
        locationLoading = state.locationLoading,
        gpsError = state.gpsError,
        onQueryChange = viewModel::onAddressQueryChange,
        onRequestGps = onRequestGps,
        onSelectLocation = viewModel::selectLocation,
        onDismiss = viewModel::closeLocationPicker,
    )
}

@Composable
private fun BranchResultsPane(
    state: PharmacyUiState,
    filteredBranches: List<il.co.pharmradar.domain.model.BranchMultiAvailability>,
    onSelectBranch: (String) -> Unit,
    onShowBranchOnMap: (String) -> Unit,
    onShowSplitOnMap: () -> Unit,
    onShowAllBranches: () -> Unit,
    onOpenAddDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val availability = state.availability
    val splitMap = remember(availability?.recommendedSplit) {
        splitStopIndexMap(availability?.recommendedSplit)
    }

    LaunchedEffect(state.selectedBranchId, filteredBranches) {
        val selId = state.selectedBranchId ?: return@LaunchedEffect
        val idx = filteredBranches.indexOfFirst { it.id == selId }
        if (idx >= 0) {
            val offset = if (availability?.recommendedSplit != null) 1 else 0
            listState.animateScrollToItem(idx + offset)
        }
    }

    Column(modifier = modifier.background(PharmColors.MapCanvas)) {
        if (state.checking && availability == null) {
            LoadingSkeletonList()
            return
        }

        if (state.checking && availability != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PharmColors.CoursePlumSoft)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = PharmColors.CoursePlum,
                )
                Text(
                    text = "סורק זמינות עדכנית בסניפים...",
                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                    color = PharmColors.CoursePlum,
                )
            }
            HorizontalDivider(color = PharmColors.HairlineStrong, thickness = 1.dp)
        }

        if (availability != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (state.checking) 0.65f else 1f),
            ) {
                val split = availability.recommendedSplit
                if (split != null) {
                    item(key = "split-card") {
                        SplitOrderCard(
                            splitPlan = split,
                            medications = availability.medications,
                            onSelectBranch = onShowBranchOnMap,
                            onShowSplitOnMap = onShowSplitOnMap,
                        )
                    }
                }

                if (filteredBranches.isEmpty()) {
                    item(key = "empty-branches") {
                        EmptyBranchesState(
                            onlyAvailable = state.onlyAvailable,
                            onShowAllBranches = onShowAllBranches,
                        )
                    }
                } else {
                    items(filteredBranches, key = { it.id }) { branch ->
                        BranchRowItem(
                            branch = branch,
                            medications = availability.medications,
                            isSelected = state.selectedBranchId == branch.id,
                            splitStopIndex = splitMap[branch.id],
                            googleHoursConfigured = state.googleHoursConfigured,
                            onSelect = { onSelectBranch(branch.id) },
                        )
                    }
                }
            }
        } else {
            // Initial empty/ready cabinet state
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
            ) {
                if (state.cabinet.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.SurfaceWhite)
                            .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                            .padding(18.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(2.dp, PharmColors.CoursePlum, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Medication,
                                contentDescription = null,
                                tint = PharmColors.CoursePlum,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "הגדר את התרופות שלך פעם אחת — ושמור לביקורים הבאים",
                            style = PharmTextStyles.Title,
                            color = PharmColors.PineDeep,
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = buildAnnotatedString {
                                    append("חפש תרופה אחת או יותר (למשל ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = PharmColors.InkPrimary)) {
                                        append("Humalog vial 10ml")
                                    }
                                    append(" או ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = PharmColors.InkPrimary)) {
                                        append("אקמול")
                                    }
                                    append("), לחץ ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = PharmColors.InkPrimary)) {
                                        append("הוסף לסל")
                                    }
                                    append(", ובדוק בלחיצה אחת היכן הכול זמין או איך לפצל בין סניפים קרובים.")
                                },
                                style = PharmTextStyles.Body,
                                color = PharmColors.InkMuted,
                            )
                        }

                        if (!state.drawerOpen) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onOpenAddDrawer,
                                shape = RoundedCornerShape(4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PharmColors.CoursePlum,
                                    contentColor = PharmColors.SurfaceWhite,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "הוסף תרופה ראשונה",
                                    style = PharmTextStyles.Label.copy(fontWeight = FontWeight.ExtraBold),
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.SurfaceWhite)
                            .border(1.dp, PharmColors.HairlineStrong, RoundedCornerShape(4.dp))
                            .padding(18.dp),
                    ) {
                        Text(
                            text = "הארון השמור מוכן לבדיקה חיה",
                            style = PharmTextStyles.Title,
                            color = PharmColors.PineDeep,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = buildAnnotatedString {
                                append("סמן את התרופות הדרושות עכשיו למעלה, בחר אזור, ולחץ על ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = PharmColors.InkPrimary)) {
                                    append("בדוק מלאי")
                                }
                                append(" כדי לאתר סניף אחד עם הכול או מסלול פיצול קצר.")
                            },
                            style = PharmTextStyles.Body,
                            color = PharmColors.InkMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingSkeletonList() {
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) { idx ->
            if (idx > 0) {
                HorizontalDivider(color = PharmColors.Hairline, thickness = 1.dp)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PharmColors.Hairline),
                )
                Box(
                    modifier = Modifier
                        .width(210.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PharmColors.HairlineStrong),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.LegendSage),
                    )
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(PharmColors.LegendSage),
                    )
                }
            }
        }
    }
}
