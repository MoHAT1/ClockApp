package com.clockapp.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.ui.theme.ClockButton
import com.clockapp.data.ClockSettings
import com.clockapp.data.IpLocationDetector
import com.clockapp.domain.city.CityCatalog
import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.ui.orientation.LocalResolvedOrientation
import com.clockapp.ui.orientation.rotatedLazyListNavigation
import com.clockapp.ui.theme.LocalClockPalette
import kotlinx.coroutines.launch
import java.time.ZoneId

private val CITY_ROW_HEIGHT = 48.dp
private val CITY_ROW_GAP = 8.dp

private data class TimezoneOption(val zoneId: String, val labelAr: String)

private val commonTimezoneOptions = listOf(
    TimezoneOption("Asia/Riyadh", "السعودية / البحرين / الكويت / قطر / العراق (+3)"),
    TimezoneOption("Asia/Beirut", "لبنان / سوريا (+2/+3)"),
    TimezoneOption("Asia/Dubai", "الإمارات / عُمان (+4)"),
    TimezoneOption("Europe/London", "لندن (0/+1)"),
    TimezoneOption("Europe/Berlin", "وسط أوروبا (+1/+2)"),
    TimezoneOption("America/Detroit", "شرق أمريكا وكندا (-5/-4)"),
    TimezoneOption("America/Los_Angeles", "غرب أمريكا (-8/-7)"),
    TimezoneOption("Australia/Sydney", "سيدني / ملبورن (+10/+11)")
)

/**
 * Shared Arabic location selector reused by both OnboardingWizardScreen and SettingsScreen:
 * - One-click online IP geolocation auto-detect
 * - Country-filtered offline Arabic CityCatalog picker
 * - Manual latitude, longitude, city name, and timezone configuration
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocationPickerContent(
    settings: ClockSettings,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    useEmbeddedLazyList: Boolean,
    primaryFocus: FocusRequester? = null,
    onCityPicked: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    val script = settings.numeralScript
    val scope = rememberCoroutineScope()

    var selectedCountry by remember { mutableStateOf(CityCatalog.countryFilterGroups.first()) }
    var statusMessage by remember { mutableStateOf("") }
    var showManualCoords by remember { mutableStateOf(settings.useCustomLocation) }
    var customName by remember(settings.customCityNameAr) { mutableStateOf(settings.customCityNameAr) }
    var customLat by remember(settings.customLatitude) { mutableStateOf(settings.customLatitude.toString()) }
    var customLon by remember(settings.customLongitude) { mutableStateOf(settings.customLongitude.toString()) }
    var customTz by remember(settings.customTimezoneId) { mutableStateOf(settings.customTimezoneId) }

    val filteredCities = remember(selectedCountry) {
        CityCatalog.citiesForCountryGroup(selectedCountry)
    }

    val cityListState = rememberLazyListState()
    LaunchedEffect(selectedCountry) { cityListState.scrollToItem(0) }

    // The setup step has a fixed height, so the long manual form scrolls there; Settings already scrolls.
    val manualScrollState = rememberScrollState()
    val scrollManualForm = useEmbeddedLazyList && showManualCoords
    LaunchedEffect(statusMessage) {
        // Messages appear at the top of the form; bring them into view.
        if (statusMessage.isNotBlank()) manualScrollState.animateScrollTo(0)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollManualForm) Modifier.verticalScroll(manualScrollState) else Modifier),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ClockButton(
                onClick = {
                    statusMessage = "جاري تحديد الموقع..."
                    scope.launch {
                        val detected = IpLocationDetector.detect()
                        if (detected != null) {
                            onUpdateSettings { it.withDetectedLocation(detected) }
                            statusMessage = "تم تحديد الموقع: ${detected.cityName}"
                            onCityPicked()
                        } else {
                            statusMessage = "تعذر تحديد الموقع عبر الإنترنت؛ اختر مدينتك من القائمة"
                        }
                    }
                },
                modifier = if (primaryFocus != null) Modifier.focusRequester(primaryFocus) else Modifier
            ) {
                Text(text = "تحديد تلقائي عبر الإنترنت", fontSize = 17.sp)
            }
            ClockButton(onClick = { showManualCoords = !showManualCoords }) {
                Text(text = if (showManualCoords) "قائمة المدن" else "إحداثيات يدوية", fontSize = 17.sp)
            }
            // Kept on this row so messages never push the options below out of view.
            val hint = when {
                statusMessage.isNotBlank() -> statusMessage
                useEmbeddedLazyList && !showManualCoords && cityListState.canScrollForward -> "▼ المزيد من المدن بالأسفل"
                scrollManualForm && manualScrollState.canScrollForward -> "▼ المنطقة الزمنية وزر الحفظ بالأسفل"
                else -> ""
            }
            if (hint.isNotEmpty()) {
                Text(
                    text = hint,
                    color = palette.secondaryAccent,
                    fontSize = 17.sp,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }

        if (showManualCoords) {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = palette.onBackground,
                unfocusedTextColor = palette.onBackground,
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.border
            )
            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text("اسم المدينة") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.dpadLeavesTextField().fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = customLat,
                    onValueChange = { customLat = it },
                    label = { Text("خط العرض") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.dpadLeavesTextField().weight(1f)
                )
                OutlinedTextField(
                    value = customLon,
                    onValueChange = { customLon = it },
                    label = { Text("خط الطول") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.dpadLeavesTextField().weight(1f)
                )
            }

            Text(
                text = "المنطقة الزمنية:",
                color = palette.onSurfaceMuted,
                fontSize = 17.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val systemZone = ZoneId.systemDefault().id
                ClockButton(onClick = { customTz = systemZone }) {
                    Text(
                        text = if (customTz == systemZone) "✓ توقيت التلفاز التلقائي" else "توقيت التلفاز التلقائي",
                        fontSize = 15.sp
                    )
                }
                commonTimezoneOptions.forEach { tz ->
                    val active = customTz == tz.zoneId
                    val label = NumeralFormatter.format(tz.labelAr, script)
                    ClockButton(onClick = { customTz = tz.zoneId }) {
                        Text(text = if (active) "✓ $label" else label, fontSize = 15.sp)
                    }
                }
            }

            ClockButton(
                onClick = {
                    val lat = customLat.trim().toDoubleOrNull()
                    val lon = customLon.trim().toDoubleOrNull()
                    if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                        val validTz = runCatching { ZoneId.of(customTz).id }.getOrDefault(ZoneId.systemDefault().id)
                        onUpdateSettings {
                            it.copy(
                                useCustomLocation = true,
                                customCityNameAr = customName.ifBlank { "موقع مخصص" },
                                customLatitude = lat,
                                customLongitude = lon,
                                customTimezoneId = validTz
                            )
                        }
                        statusMessage = "تم حفظ الإحداثيات والمنطقة الزمنية بنجاح"
                        onCityPicked()
                    } else {
                        statusMessage = "يرجى إدخال قيم صالحة لخط العرض والطول"
                    }
                }
            ) {
                Text(text = "حفظ الإحداثيات", fontSize = 18.sp)
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CityCatalog.countryFilterGroups.forEach { country ->
                    val active = country == selectedCountry
                    ClockButton(onClick = { selectedCountry = country }) {
                        Text(text = if (active) "✓ $country" else country, fontSize = 15.sp)
                    }
                }
            }

            if (useEmbeddedLazyList) {
                val columns = if (LocalResolvedOrientation.current.useVerticalLayout) 3 else 4
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    // Show whole rows only, so no city button is ever cut in half.
                    val rowPitch = CITY_ROW_HEIGHT + CITY_ROW_GAP
                    val visibleRows = (maxHeight / rowPitch).toInt().coerceAtLeast(1)
                    LazyColumn(
                        state = cityListState,
                        modifier = Modifier
                            .height(rowPitch * visibleRows)
                            .rotatedLazyListNavigation(cityListState),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = CITY_ROW_GAP / 2),
                        verticalArrangement = Arrangement.spacedBy(CITY_ROW_GAP)
                    ) {
                        items(filteredCities.chunked(columns)) { rowCities ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowCities.forEach { city ->
                                    val isSelected = !settings.useCustomLocation && settings.selectedCityId == city.id
                                    ClockButton(
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(selectedCityId = city.id, useCustomLocation = false)
                                            }
                                            statusMessage = ""
                                            onCityPicked()
                                        },
                                        modifier = Modifier.weight(1f).height(CITY_ROW_HEIGHT)
                                    ) {
                                        Text(
                                            text = if (isSelected) "✓ ${city.nameAr}" else city.nameAr,
                                            fontSize = 17.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                                repeat(columns - rowCities.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCities.forEach { city ->
                        val active = !settings.useCustomLocation && settings.selectedCityId == city.id
                        ClockButton(
                            onClick = {
                                onUpdateSettings { it.copy(selectedCityId = city.id, useCustomLocation = false) }
                                statusMessage = "تم اختيار ${city.displayLabelAr}"
                                onCityPicked()
                            }
                        ) {
                            Text(if (active) "✓ ${city.nameAr}" else city.nameAr, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}
