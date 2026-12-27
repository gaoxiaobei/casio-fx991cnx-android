package com.casio.fx991cnx

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.casio.fx991cnx.controller.CalculatorController
import com.casio.fx991cnx.engine.*
import com.casio.fx991cnx.ui.keypad.Fx991CnxHeader
import com.casio.fx991cnx.ui.keypad.Fx991CnxKeypad
import com.casio.fx991cnx.ui.lcd.ClassWizLcd
import com.casio.fx991cnx.ui.theme.ChassisPalettes

class MainActivity : ComponentActivity() {

    private lateinit var controller: CalculatorController

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val savedSettings = loadSettings()
        controller = CalculatorController(
            initialSettings = savedSettings,
            onSettingsChanged = { saveSettings(it) }
        )

        setContent {
            Fx991CnxApp(controller = controller)
        }
    }

    private fun loadSettings(): CalcSettings {
        val prefs = getSharedPreferences("fx991cnx_prefs", Context.MODE_PRIVATE)
        return CalcSettings(
            angleUnit = enumValueOrDefault(prefs.getString("angle", null), AngleUnit.DEG),
            ioFormat = enumValueOrDefault(prefs.getString("io", null), InputOutputFormat.MATH_I_MATH_O),
            numberFormat = enumValueOrDefault(prefs.getString("numfmt", null), NumberFormatMode.NORM1),
            fixDigits = prefs.getInt("fix", 3),
            sciDigits = prefs.getInt("sci", 5),
            engSymbol = prefs.getBoolean("eng", false),
            fractionMode = enumValueOrDefault(prefs.getString("frac", null), FractionDisplayMode.IMPROPER),
            complexMode = enumValueOrDefault(prefs.getString("cmplx", null), ComplexDisplayMode.RECTANGULAR),
            statFrequency = prefs.getBoolean("freq", false),
            tableTwoFunctions = prefs.getBoolean("table2", true),
            digitSeparator = prefs.getBoolean("sep", false),
            language = enumValueOrDefault(prefs.getString("lang", null), LanguageMode.ZH),
            chassisTheme = enumValueOrDefault(prefs.getString("theme", null), ChassisTheme.CLASSIC_BLACK),
            lcdContrast = prefs.getFloat("contrast", 0.55f),
            hapticFeedback = prefs.getBoolean("haptic", true)
        )
    }

    private fun saveSettings(s: CalcSettings) {
        getSharedPreferences("fx991cnx_prefs", Context.MODE_PRIVATE).edit()
            .putString("angle", s.angleUnit.name)
            .putString("io", s.ioFormat.name)
            .putString("numfmt", s.numberFormat.name)
            .putInt("fix", s.fixDigits)
            .putInt("sci", s.sciDigits)
            .putBoolean("eng", s.engSymbol)
            .putString("frac", s.fractionMode.name)
            .putString("cmplx", s.complexMode.name)
            .putBoolean("freq", s.statFrequency)
            .putBoolean("table2", s.tableTwoFunctions)
            .putBoolean("sep", s.digitSeparator)
            .putString("lang", s.language.name)
            .putString("theme", s.chassisTheme.name)
            .putFloat("contrast", s.lcdContrast)
            .putBoolean("haptic", s.hapticFeedback)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T {
        if (name == null) return default
        return try { enumValueOf<T>(name) } catch (_: Exception) { default }
    }
}

@Composable
fun Fx991CnxApp(controller: CalculatorController) {
    val state by controller.state.collectAsState()
    val palette = ChassisPalettes.of(state.settings.chassisTheme)

    // Light chassis colours need dark system-bar icons and vice versa.
    val lightChassis = state.settings.chassisTheme == ChassisTheme.PEARL_WHITE ||
        state.settings.chassisTheme == ChassisTheme.SAKURA_PINK
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightChassis
                isAppearanceLightNavigationBars = lightChassis
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.bodyTop, palette.bodyBottom)))
            // Signature Casio fx-991CN X subtle diagonal carbon-weave micro-texture (cached per size)
            .drawWithCache {
                val step = 14.dp.toPx()
                val stroke = 1.dp.toPx()
                val color = palette.weaveStripe.copy(alpha = 0.25f)
                val w = size.width
                val h = size.height
                onDrawBehind {
                    var x = -h
                    while (x < w + h) {
                        drawLine(color, Offset(x, 0f), Offset(x + h, h), stroke)
                        x += step
                    }
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxHeight()
                // Keep calculator proportions on tablets / foldables / landscape
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .systemBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            // LCD scales with available height: compact on small phones, roomier on tall ones.
            val lcdHeight = (maxHeight * 0.22f).coerceIn(132.dp, 210.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Brand & 4-cell Solar Panel
                Fx991CnxHeader(
                    palette = palette,
                    settings = state.settings
                )

                // High-resolution 192x63 ClassWiz LCD Display
                ClassWizLcd(
                    state = state,
                    matrixStore = controller.matrixStore,
                    vectorStore = controller.vectorStore,
                    palette = palette,
                    onSelectMainMenuMode = { controller.selectMainMenuIndex(it) },
                    onSelectListOption = { controller.selectListOptionIndex(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(lcdHeight)
                )

                // Authentic 50-key Hardware Keypad
                Fx991CnxKeypad(
                    palette = palette,
                    hapticEnabled = state.settings.hapticFeedback,
                    shiftActive = state.shiftActive,
                    alphaActive = state.alphaActive,
                    onKeyPress = { controller.onKeyPress(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}
