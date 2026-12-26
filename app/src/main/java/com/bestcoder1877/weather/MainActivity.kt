package com.bestcoder1877.weather

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.tween
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import com.bestcoder1877.weather.ui.theme.WeatherTheme
import android.location.Criteria
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { controller ->
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            WeatherTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    App(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@SuppressLint("DefaultLocale")
@RequiresApi(Build.VERSION_CODES.O)
@RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
@Composable
fun App(modifier: Modifier = Modifier) {
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val itemSize = if (isTablet) 120.dp else 84.dp
    val visualItemSize = if (isTablet) 120.dp else 84.dp
    val radiusPx = if (isTablet) 1200f else 800f
    val carouselVerticalOffset = if (isTablet) (-120).dp else (-80).dp
    val carouselHeight = if (isTablet) 240.dp else 180.dp
    val tempTextSize = if (isTablet) 144.sp else 96.sp
    val subtextSize = if (isTablet) 24.sp else 18.sp
    val feelsLikeSize = if (isTablet) 28.sp else 20.sp
    val timeLabelSize = if (isTablet) 24.sp else 18.sp
    val circleSizeFactor = if (isTablet) 12f else 10f
    val tempTopPadding = if (isTablet) 280.dp else 200.dp
    val timeTopPadding = if (isTablet) 80.dp else 60.dp
    val subtextTopPadding = if (isTablet) 260.dp else 200.dp

    var swiped by remember { mutableStateOf(false) }
    var doneSwiping by remember { mutableStateOf(false) }
    var doneUnSwiping by remember { mutableStateOf(true) }
    var lat by remember { mutableDoubleStateOf(0.0) }
    var lon by remember { mutableDoubleStateOf(0.0) }
    val context = LocalContext.current

    var currentDateTime by remember { mutableStateOf(LocalDateTime.now()) }
    var forecastTimes by remember { mutableStateOf<List<LocalDateTime>>(emptyList()) }
    var selectedHour by remember { mutableIntStateOf(0) }
    var lastTriggeredHour by remember { mutableIntStateOf(Int.MIN_VALUE) }
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }

    val locationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val fine = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
            val coarse = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (fine || coarse) {
                val manager = ContextCompat.getSystemService(context, LocationManager::class.java)
                if (manager != null) {
                    val provider = when {
                        fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                            LocationManager.GPS_PROVIDER

                        coarse && manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                            LocationManager.NETWORK_PROVIDER

                        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                            LocationManager.GPS_PROVIDER

                        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                            LocationManager.NETWORK_PROVIDER

                        else -> null
                    }
                    if (provider != null) {
                        val location = manager.getLastKnownLocation(provider)
                        if (location != null) {
                            lat = location.latitude
                            lon = location.longitude
                        } else {
                            val criteria = Criteria().apply {
                                accuracy = Criteria.ACCURACY_HIGH
                                powerRequirement = Criteria.POWER_HIGH
                            }
                            val bestProvider = manager.getBestProvider(criteria, true) ?: provider
                            manager.requestLocationUpdates(
                                bestProvider,
                                2000L,
                                0f,
                                object : android.location.LocationListener {
                                    override fun onLocationChanged(loc: android.location.Location) {
                                        lat = loc.latitude
                                        lon = loc.longitude
                                        manager.removeUpdates(this)
                                    }

                                    override fun onStatusChanged(
                                        provider: String?,
                                        status: Int,
                                        extras: android.os.Bundle?
                                    ) {
                                    }

                                    override fun onProviderEnabled(provider: String) {}
                                    override fun onProviderDisabled(provider: String) {}
                                }
                            )
                        }
                    }
                }
            }
        }

    val hours = remember(forecastTimes, currentDateTime) {
        forecastTimes.map { dateTime ->
            if (dateTime.toLocalDate() == currentDateTime.toLocalDate() && dateTime.hour == currentDateTime.hour) {
                "NOW"
            } else {
                val displayHour = when {
                    dateTime.hour == 0 -> 12
                    dateTime.hour > 12 -> dateTime.hour - 12
                    else -> dateTime.hour
                }
                val day = when {
                    dateTime.toLocalDate() == currentDateTime.toLocalDate() -> ""
                    dateTime.toLocalDate() == currentDateTime.toLocalDate().plusDays(1) -> "TOM "
                    else -> "${dateTime.dayOfWeek.name.take(3)} "
                }
                "$day$displayHour ${if (dateTime.hour < 12) "AM" else "PM"}"
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            currentDateTime = LocalDateTime.now()
            val now = currentDateTime
            val secondsUntilNextHour = (60 - now.minute) * 60 - now.second
            delay((secondsUntilNextHour * 1000L).milliseconds)
        }
    }

    LaunchedEffect(Unit) {
        locationPermission.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    var temperature by remember { mutableStateOf("__") }
    var feelsLike by remember { mutableStateOf("__") }
    var weatherCode by remember { mutableIntStateOf(0) }
    var temperatures by remember { mutableStateOf<List<String>>(emptyList()) }
    var feels by remember { mutableStateOf<List<String>>(emptyList()) }
    var codes by remember { mutableStateOf<List<Int>>(emptyList()) }
    var precipitation by remember { mutableStateOf<List<String>>(emptyList()) }
    var precipitationProbability by remember { mutableStateOf<List<String>>(emptyList()) }
    var snowfall by remember { mutableStateOf<List<String>>(emptyList()) }
    var wind by remember { mutableStateOf<List<String>>(emptyList()) }
    var sunrises by remember { mutableStateOf<List<LocalDateTime?>>(emptyList()) }
    var sunsets by remember { mutableStateOf<List<LocalDateTime?>>(emptyList()) }
    var currentTemperature by remember { mutableStateOf("__") }
    var currentFeelsLike by remember { mutableStateOf("__") }
    var currentWeatherCode by remember { mutableIntStateOf(0) }

    suspend fun refresh() {
        if (lat == 0.0 && lon == 0.0) return
        val url =
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,weather_code&hourly=temperature_2m,cloud_cover,wind_speed_10m,apparent_temperature,weather_code,precipitation,precipitation_probability,snowfall&daily=sunrise,sunset&forecast_days=7&timezone=auto"
        val response = withContext(Dispatchers.IO) { URL(url).readText() }
        val json = JSONObject(response)
        val current = json.getJSONObject("current")
        currentTemperature = current.getDouble("temperature_2m").toString()
        currentFeelsLike = current.getDouble("apparent_temperature").toString()
        currentWeatherCode = current.getInt("weather_code")
        val hourly = json.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val windArray = hourly.getJSONArray("wind_speed_10m")
        val temps = hourly.getJSONArray("temperature_2m")
        val feelsArray = hourly.getJSONArray("apparent_temperature")
        val codesArray = hourly.getJSONArray("weather_code")
        val precipArray = hourly.getJSONArray("precipitation")
        val precipProbArray = hourly.getJSONArray("precipitation_probability")
        val snowArray = hourly.getJSONArray("snowfall")
        val daily = json.getJSONObject("daily")
        val sunriseArray = daily.getJSONArray("sunrise")
        val sunsetArray = daily.getJSONArray("sunset")
        forecastTimes = (0 until times.length()).map { LocalDateTime.parse(times.getString(it)) }
        temperatures = (0 until temps.length()).map { temps.getString(it) }
        feels = (0 until feelsArray.length()).map { feelsArray.getString(it) }
        codes = (0 until codesArray.length()).map { codesArray.getInt(it) }
        precipitation = (0 until precipArray.length()).map { precipArray.getString(it) }
        precipitationProbability = (0 until precipProbArray.length()).map {
            if (precipProbArray.isNull(it)) "" else precipProbArray.getString(it)
        }
        snowfall = (0 until snowArray.length()).map { snowArray.getString(it) }
        wind = (0 until windArray.length()).map { windArray.getString(it) }
        sunrises = (0 until sunriseArray.length()).map {
            if (sunriseArray.isNull(it)) null else LocalDateTime.parse(sunriseArray.getString(it))
        }
        sunsets = (0 until sunsetArray.length()).map {
            if (sunsetArray.isNull(it)) null else LocalDateTime.parse(sunsetArray.getString(it))
        }
        val now = LocalDateTime.now()
        val currentIndex = forecastTimes.indexOfFirst { time ->
            time.year == now.year && time.monthValue == now.monthValue && time.dayOfMonth == now.dayOfMonth && time.hour == now.hour
        }
        if (currentIndex >= 0) selectedHour = currentIndex
    }

    LaunchedEffect(lat, lon) { refresh() }

    LaunchedEffect(
        selectedHour,
        forecastTimes,
        currentTemperature,
        currentFeelsLike,
        currentWeatherCode,
        precipitation
    ) {
        if (selectedHour in forecastTimes.indices) {
            val selectedTime = forecastTimes[selectedHour]
            val now = LocalDateTime.now()
            val isNow =
                selectedTime.year == now.year && selectedTime.monthValue == now.monthValue && selectedTime.dayOfMonth == now.dayOfMonth && selectedTime.hour == now.hour
            if (isNow) {
                temperature = currentTemperature
                feelsLike = currentFeelsLike
                weatherCode = currentWeatherCode
            } else {
                temperature = temperatures[selectedHour]
                feelsLike = feels[selectedHour]
                weatherCode = codes[selectedHour]
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(5.minutes)
            refresh()
        }
    }

    val background = R.drawable.clear
    val jetbrainsmono = FontFamily(Font(R.font.jetbrains_mono_regular))
    val textOffset by animateDpAsState(
        targetValue = if (swiped) 300.dp else 0.dp,
        animationSpec = tween(800),
        label = ""
    )

    val carouselAlpha by animateFloatAsState(
        targetValue = if (!swiped && doneUnSwiping) 1f else 0f,
        animationSpec = tween(300),
        label = ""
    )

    val subtextAlpha by animateFloatAsState(
        targetValue = if (swiped && doneSwiping) 1f else 0f,
        animationSpec = tween(300),
        label = ""
    )

    LaunchedEffect(swiped, textOffset) {
        val target = if (swiped) 300.dp else 0.dp
        if (textOffset == target) {
            delay(50)
            if (swiped) {
                doneSwiping = true
                doneUnSwiping = false
            } else {
                doneUnSwiping = true
                doneSwiping = false
            }
        }
    }

    val lazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { swiped = !swiped }) { _, _ -> }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    val now = LocalDateTime.now()
                    val index = forecastTimes.indexOfFirst { time ->
                        time.year == now.year && time.monthValue == now.monthValue && time.dayOfMonth == now.dayOfMonth && time.hour == now.hour
                    }
                    if (index >= 0 && index != selectedHour) {
                        selectedHour = index
                        val targetIndex = 1200 + index
                        scope.launch {
                            lazyListState.scrollToItem(targetIndex)
                            withFrameNanos { }
                            val viewportWidth = lazyListState.layoutInfo.viewportSize.width
                            val itemWidth =
                                lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }?.size
                                    ?: 0
                            if (viewportWidth > 0 && itemWidth > 0) {
                                lazyListState.scrollBy(-((viewportWidth - itemWidth) / 2f))
                            }
                        }
                    }
                })
            }) {
        Image(
            painter = painterResource(background),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .blur(20.dp),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.15f))
        )
        val precipAmount = precipitation.getOrNull(selectedHour)?.toDoubleOrNull() ?: 0.0
        // Probability unavailable (null): fall back to any measured precipitation.
        val precipProbabilityValue = precipitationProbability.getOrNull(selectedHour)?.toDoubleOrNull()
            ?: if (precipAmount > 0.0) 100.0 else 0.0
        WeatherEffects(weatherCode, Modifier.fillMaxSize(), precipProbabilityValue)
        val scale by animateFloatAsState(
            targetValue = if (swiped) 10f else 1f,
            animationSpec = tween(800),
            label = ""
        )
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .size((this@BoxWithConstraints.maxWidth * circleSizeFactor).coerceAtMost(30000.dp))
                    .offset(y = -this@BoxWithConstraints.maxWidth / 2)
                    .scale(scale)
                    .background(color = Color(0xFFC2D52D), shape = CircleShape)
            )
            LaunchedEffect(hours) {
                if (hours.isEmpty()) return@LaunchedEffect
                val targetIndex = 1200 + selectedHour.coerceIn(0, hours.lastIndex)
                lazyListState.scrollToItem(targetIndex)
                withFrameNanos { }
                val viewportWidth = lazyListState.layoutInfo.viewportSize.width
                val itemWidth =
                    lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }?.size
                        ?: 0
                if (viewportWidth > 0 && itemWidth > 0) lazyListState.scrollBy(-((viewportWidth - itemWidth) / 2f))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(carouselHeight)
                    .align(Alignment.BottomCenter)
                    .offset(y = carouselVerticalOffset)
                    .alpha(carouselAlpha)
            ) {
                CircularCarouselList(
                    lazyListState = lazyListState,
                    items = hours.ifEmpty { listOf("") },
                    totalItems = 2400,
                    startIndex = 1200,
                    itemSize = itemSize,
                    visualItemSize = visualItemSize,
                    radiusPx = radiusPx,
                    density = LocalDensity.current,
                    fontFamily = jetbrainsmono,
                    onSelectedHour = { index ->
                        if (index in temperatures.indices && index != selectedHour) {
                            selectedHour = index
                            if (index != lastTriggeredHour) {
                                lastTriggeredHour = index
                                vibrator?.vibrate(VibrationEffect.createOneShot(40, 255))
                            }
                        }
                    })
            }
            val precipVal = precipitation.getOrNull(selectedHour)?.toDoubleOrNull() ?: 0.0
            val snowVal = snowfall.getOrNull(selectedHour)?.toDoubleOrNull() ?: 0.0
            val windVal = wind.getOrNull(selectedHour)?.toDoubleOrNull() ?: 0.0
            val hasPrecip = precipVal > 0.0 || snowVal > 0.0
            val isSnow = snowVal > precipVal || (weatherCode in listOf(71, 73, 75, 77, 85, 86))
            val precipText = precipitationProbability.getOrNull(selectedHour)?.takeIf { it.isNotBlank() }
                ?: if (precipVal > 0.0) "100" else "0"
            val totalPrecipAmount = if (isSnow) snowVal else precipVal
            val precipTypeWord = if (isSnow) "snow" else "rain"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = subtextTopPadding)
                    .alpha(subtextAlpha),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (hasPrecip) {
                    Text(
                        text = "$precipText% chance of $precipTypeWord",
                        style = TextStyle(
                            fontSize = subtextSize,
                            fontFamily = jetbrainsmono,
                            color = Color(0xFF1A1A1A),
                            fontWeight = FontWeight(500),
                            textAlign = TextAlign.Center,
                            letterSpacing = 2.sp
                        )
                    )
                    Text(
                        text = "$totalPrecipAmount mm",
                        style = TextStyle(
                            fontSize = subtextSize * 0.8f,
                            fontFamily = jetbrainsmono,
                            color = Color(0xFF1A1A1A).copy(alpha = 0.8f),
                            fontWeight = FontWeight(400),
                            textAlign = TextAlign.Center,
                            letterSpacing = 1.5.sp
                        )
                    )
                }
                val selectedTime = forecastTimes.getOrNull(selectedHour)
                if (selectedTime != null) {
                    val dayIndex = sunrises.indexOfFirst { it?.toLocalDate() == selectedTime.toLocalDate() }
                    val sunrise = sunrises.getOrNull(dayIndex)
                    val sunset = sunsets.getOrNull(dayIndex)
                    sunrise?.takeIf { it.hour == selectedTime.hour }?.let {
                        val hour = if (it.hour % 12 == 0) 12 else it.hour % 12
                        Text(
                            text = "sunrise: $hour:${it.minute.toString().padStart(2, '0')} ${if (it.hour < 12) "AM" else "PM"}",
                            style = TextStyle(
                                fontSize = subtextSize * 0.8f,
                                fontFamily = jetbrainsmono,
                                color = Color(0xFF1A1A1A).copy(alpha = 0.8f),
                                fontWeight = FontWeight(400),
                                textAlign = TextAlign.Center,
                                letterSpacing = 1.5.sp
                            )
                        )
                    }
                    sunset?.takeIf { it.hour == selectedTime.hour }?.let {
                        val hour = if (it.hour % 12 == 0) 12 else it.hour % 12
                        Text(
                            text = "sunset: $hour:${it.minute.toString().padStart(2, '0')} ${if (it.hour < 12) "AM" else "PM"}",
                            style = TextStyle(
                                fontSize = subtextSize * 0.8f,
                                fontFamily = jetbrainsmono,
                                color = Color(0xFF1A1A1A).copy(alpha = 0.8f),
                                fontWeight = FontWeight(400),
                                textAlign = TextAlign.Center,
                                letterSpacing = 1.5.sp
                            )
                        )
                    }
                }
                Text(
                    text = "wind speed: $windVal",
                    style = TextStyle(
                        fontSize = subtextSize * 0.8f,
                        fontFamily = jetbrainsmono,
                        color = Color(0xFF1A1A1A).copy(alpha = 0.8f),
                        fontWeight = FontWeight(400),
                        textAlign = TextAlign.Center,
                        letterSpacing = 1.5.sp
                    )
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = textOffset)
            ) {
                Text(
                    text = "${temperature}°C",
                    modifier = Modifier
                        .padding(top = tempTopPadding)
                        .fillMaxWidth(),
                    style = TextStyle(
                        fontSize = tempTextSize,
                        fontFamily = jetbrainsmono,
                        color = Color.Black,
                        fontWeight = FontWeight(400),
                        textAlign = TextAlign.Center
                    )
                )
                Text(
                    text = "Feels Like ${feelsLike}°C",
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(
                        fontSize = feelsLikeSize,
                        fontFamily = jetbrainsmono,
                        fontWeight = FontWeight(400),
                        color = Color.Black,
                        textAlign = TextAlign.Center
                    )
                )
                val selectedTime = forecastTimes.getOrNull(selectedHour) ?: currentDateTime
                val now = LocalDateTime.now()
                val dayLabel = when {
                    selectedTime.toLocalDate() == now.toLocalDate() -> "Today"
                    selectedTime.toLocalDate() == now.toLocalDate().plusDays(1) -> "Tomorrow"
                    else -> selectedTime.dayOfWeek.name.take(3)
                }
                val hour12 = if (selectedTime.hour % 12 == 0) 12 else selectedTime.hour % 12
                val amPm = if (selectedTime.hour < 12) "AM" else "PM"
                Text(
                    text = "$dayLabel at $hour12 $amPm",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = timeTopPadding, bottom = 8.dp)
                        .alpha(subtextAlpha),
                    style = TextStyle(
                        fontSize = timeLabelSize,
                        fontFamily = jetbrainsmono,
                        color = Color(0xFF1A1A1A),
                        fontWeight = FontWeight(500),
                        textAlign = TextAlign.Center,
                        letterSpacing = 2.sp
                    )
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "Phone", device = "pixel_7")
@Composable
fun AppPreviewPhone() {
    WeatherTheme { App() }
}

@Preview(showBackground = true, name = "Tablet", device = "pixel_tablet")
@Composable
fun AppPreviewTablet() {
    WeatherTheme { App() }
}
