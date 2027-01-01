package `in`.karthik.sitepulse.officina.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.karthik.sitepulse.officina.Mail
import `in`.karthik.sitepulse.officina.Stage
import `in`.karthik.sitepulse.officina.Texts
import `in`.karthik.sitepulse.officina.Work
import java.time.LocalDate
import java.time.LocalTime

/** The colours a workshop can choose for its papers and its app. */
val BRANDS = listOf("Blu" to Color(0xFF0B57A4), "Rosso" to Color(0xFFB3261E), "Verde" to Color(0xFF14694B), "Arancio" to Color(0xFFA84B00), "Grafite" to Color(0xFF37474F), "Viola" to Color(0xFF5B3FA0))

/** Narrow capitals and figures, like a dashboard. Every Android has this font. */
val Narrow = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal), Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold))

@Composable
fun OfficinaTheme(brand: Int, look: String, content: @Composable () -> Unit) {
    val dark = look == "dark" || look == "auto" && isSystemInDarkTheme(); val b = BRANDS.getOrElse(brand) { BRANDS[0] }.second
    val colors = if (dark) darkColorScheme(primary = lerp(b, Color.White, .58f), onPrimary = Color(0xFF0B1015), primaryContainer = lerp(b, Color(0xFF12171C), .35f), onPrimaryContainer = Color.White, secondary = Color(0xFFF2B84B), onSecondary = Color(0xFF241800), secondaryContainer = Color(0xFF2A333B), onSecondaryContainer = Color(0xFFE8EDF1),
        background = Color(0xFF0F1418), onBackground = Color(0xFFE8EDF1), surface = Color(0xFF0F1418), onSurface = Color(0xFFE8EDF1), surfaceVariant = Color(0xFF242C33), onSurfaceVariant = Color(0xFFAEB9C2), surfaceContainer = Color(0xFF161C21), surfaceContainerLow = Color(0xFF1A2127), surfaceContainerHigh = Color(0xFF222A31), surfaceContainerHighest = Color(0xFF2A333B), outline = Color(0xFF5B6770), outlineVariant = Color(0xFF2F3840), error = Color(0xFFFF8F85), onError = Color(0xFF3A0603))
    else lightColorScheme(primary = b, onPrimary = Color.White, primaryContainer = lerp(b, Color.White, .86f), onPrimaryContainer = lerp(b, Color.Black, .45f), secondary = Color(0xFF8A5A00), onSecondary = Color.White, secondaryContainer = Color(0xFFE6EBEF), onSecondaryContainer = Color(0xFF1B2329),
        background = Color(0xFFF1F4F6), onBackground = Color(0xFF161C21), surface = Color(0xFFF1F4F6), onSurface = Color(0xFF161C21), surfaceVariant = Color(0xFFE2E8EC), onSurfaceVariant = Color(0xFF51606B), surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFF7F9FA), surfaceContainerHighest = Color(0xFFE6EBEF), outline = Color(0xFF8593A0), outlineVariant = Color(0xFFD3DBE1), error = Color(0xFFB3261E), onError = Color.White)
    val t = Typography()
    fun TextStyle.narrow() = copy(fontFamily = Narrow, fontWeight = FontWeight.Bold)
    MaterialTheme(colors, typography = t.copy(displaySmall = t.displaySmall.narrow(), headlineLarge = t.headlineLarge.narrow(), headlineMedium = t.headlineMedium.narrow(), headlineSmall = t.headlineSmall.narrow(), titleLarge = t.titleLarge.narrow(), titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold)),
        shapes = Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp)), content = content)
}

val isDark @Composable get() = MaterialTheme.colorScheme.background.luminance() < .4f
val good @Composable get() = if (isDark) Color(0xFF6FD6A3) else Color(0xFF14694B)
val warn @Composable get() = if (isDark) Color(0xFFF2B84B) else Color(0xFF8A5A00)
val bad @Composable get() = MaterialTheme.colorScheme.error
val soft @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun stageColor(s: Stage): Color = when (s) {
    Stage.BOOKED -> if (isDark) Color(0xFF8AB8F0) else Color(0xFF1F5FA8); Stage.ARRIVED, Stage.INSPECTION -> if (isDark) Color(0xFF7FD3DC) else Color(0xFF0E6E78); Stage.APPROVAL -> warn; Stage.REPAIRING -> if (isDark) Color(0xFFC6AEF5) else Color(0xFF5B3FA0)
    Stage.READY, Stage.PAID -> good; Stage.DELIVERED -> if (isDark) Color(0xFFF5A68C) else Color(0xFF9A3B16); Stage.CANCELLED -> soft
}
fun stageIcon(s: Stage) = when (s) { Stage.BOOKED -> Icons.Filled.Event; Stage.ARRIVED -> Icons.Filled.Login; Stage.INSPECTION -> Icons.Filled.Search; Stage.APPROVAL -> Icons.Filled.HourglassTop; Stage.REPAIRING -> Icons.Filled.Build; Stage.READY -> Icons.Filled.CheckCircle; Stage.DELIVERED -> Icons.Filled.DirectionsCar; Stage.PAID -> Icons.Filled.Paid; Stage.CANCELLED -> Icons.Filled.Cancel }
fun workIcon(w: Work) = when (w) { Work.SERVICE -> Icons.Filled.Build; Work.INSPECTION -> Icons.Filled.Verified; Work.OIL -> Icons.Filled.OilBarrel; Work.TYRES -> Icons.Filled.TireRepair; Work.BRAKES -> Icons.Filled.TripOrigin; Work.BATTERY -> Icons.Filled.BatteryChargingFull; Work.INSURANCE -> Icons.Filled.Shield; Work.REPAIR -> Icons.Filled.CarRepair; Work.DIAGNOSIS -> Icons.Filled.Troubleshoot }
fun mailIcon(m: Mail) = when (m) { Mail.PAYMENT -> Icons.Filled.Paid; Mail.QUOTE -> Icons.Filled.Description; Mail.READY -> Icons.Filled.CheckCircle; Mail.REVIEW, Mail.FEEDBACK -> Icons.Filled.Star; Mail.BOOKED, Mail.REMIND -> Icons.Filled.Event; Mail.PROMO -> Icons.Filled.Campaign; Mail.INACTIVE -> Icons.Filled.PersonSearch; else -> Icons.Filled.Notifications }

/** The number plate is how a workshop recognises a car, so it looks like one. */
@Composable
fun PlateTag(plate: String, modifier: Modifier = Modifier, big: Boolean = false) {
    val h = if (big) 40.dp else 24.dp; val shape = RoundedCornerShape(if (big) 6.dp else 4.dp)
    Row(modifier.height(h).clip(shape).background(Color.White).border(1.dp, Color(0xFF9AA5AE), shape), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(if (big) 12.dp else 7.dp).fillMaxHeight().background(Color(0xFF1B3F94)))
        val shown = if (Regex("[A-Z]{2}[0-9]{3}[A-Z]{2}").matches(plate)) "${plate.take(2)} ${plate.substring(2, 5)} ${plate.takeLast(2)}" else plate
        Text(shown, Modifier.padding(horizontal = if (big) 12.dp else 6.dp).semantics { contentDescription = plate }, color = Color(0xFF15181B), fontFamily = Narrow, fontWeight = FontWeight.Bold, fontSize = with(LocalDensity.current) { (if (big) 24.dp else 14.dp).toSp() }, letterSpacing = with(LocalDensity.current) { 1.dp.toSp() }, maxLines = 1)
        Box(Modifier.width(if (big) 12.dp else 7.dp).fillMaxHeight().background(Color(0xFF1B3F94)))
    }
}

@Composable
fun Tile(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, edge: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, contentColor = MaterialTheme.colorScheme.onSurface); val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val inside: @Composable ColumnScope.() -> Unit = { Row(Modifier.height(IntrinsicSize.Min)) { if (edge != null) Box(Modifier.width(5.dp).fillMaxHeight().background(edge)); Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) } }
    if (onClick == null) Card(modifier.fillMaxWidth(), colors = colors, border = border, content = inside) else Card(onClick, modifier.fillMaxWidth(), colors = colors, border = border, content = inside)
}

@Composable
fun Stat(icon: ImageVector, value: String, label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) = Card(onClick, modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = .16f)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = color) }
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, fontSize = 13.sp, lineHeight = 16.sp, color = soft)
    }
}

@Composable fun Head(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) = Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge); if (action != null) TextButton(onAction) { Text(action) } }
@Composable fun Small(text: String, color: Color = soft, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = 13.sp, lineHeight = 18.sp, color = color)
@Composable fun Body(text: String, color: Color = MaterialTheme.colorScheme.onSurface, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = 15.sp, lineHeight = 20.sp, color = color)
@Composable fun Strong(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.titleMedium)
@Composable fun Pair2(a: String, b: String, strong: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface) = Row(Modifier.fillMaxWidth()) { Text(a, Modifier.weight(1f), fontSize = 15.sp, color = if (strong) color else soft, fontWeight = if (strong) FontWeight.Bold else null); Text(b, fontSize = if (strong) 17.sp else 15.sp, color = color, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.End) }

@Composable
fun Chip(text: String, color: Color, icon: ImageVector? = null) = Row(Modifier.clip(CircleShape).background(color.copy(alpha = .15f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = color); Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1) }

@Composable
fun Empty(icon: ImageVector, text: String, action: String? = null, onAction: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) { Icon(icon, null, Modifier.size(40.dp), tint = soft); Text(text, color = soft, textAlign = TextAlign.Center); if (action != null) FilledTonalButton(onAction) { Text(action) } }

@Composable
fun Field(title: String, value: String, modifier: Modifier = Modifier, keys: KeyboardType = KeyboardType.Text, lines: Int = 1, max: Int = 120, help: String? = null, trailing: (@Composable () -> Unit)? = null, change: (String) -> Unit) =
    OutlinedTextField(value, { change(it.take(max)) }, modifier.fillMaxWidth(), label = { Text(title) }, singleLine = lines == 1, minLines = lines, keyboardOptions = KeyboardOptions(keyboardType = keys), supportingText = help?.let { { Text(it) } }, trailingIcon = trailing, shape = MaterialTheme.shapes.medium)

/** A date as people write it here: 04/01/2027. The calendar button fills it in. */
@Composable
fun DateField(title: String, value: String, modifier: Modifier = Modifier, change: (String) -> Unit) {
    val context = LocalContext.current; val shown = Texts.typed(value)
    fun pick() { val d = shown?.let(Texts::date) ?: LocalDate.now(); DatePickerDialog(context, { _, y, m, n -> change(Texts.day("${LocalDate.of(y, m + 1, n)}")) }, d.year, d.monthValue - 1, d.dayOfMonth).show() }
    OutlinedTextField(value, { change(it.take(10)) }, modifier.fillMaxWidth(), label = { Text(title) }, singleLine = true, isError = shown == null, placeholder = { Text("gg/mm/aaaa") }, trailingIcon = { IconButton(::pick) { Icon(Icons.Outlined.CalendarMonth, title) } }, shape = MaterialTheme.shapes.medium)
}

@Composable
fun TimeField(title: String, value: String, modifier: Modifier = Modifier, change: (String) -> Unit) {
    val context = LocalContext.current; val at = runCatching { LocalTime.parse(value.trim().padStart(5, '0')) }.getOrNull()
    OutlinedTextField(value, { change(it.take(5)) }, modifier.fillMaxWidth(), label = { Text(title) }, singleLine = true, isError = value.isNotEmpty() && at == null, placeholder = { Text("09:00") }, trailingIcon = { IconButton({ TimePickerDialog(context, { _, h, m -> change("${LocalTime.of(h, m)}") }, at?.hour ?: 9, at?.minute ?: 0, true).show() }) { Icon(Icons.Outlined.Schedule, title) } }, shape = MaterialTheme.shapes.medium)
}

@Composable
fun Toggle(title: String, on: Boolean, help: String? = null, change: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(on, role = Role.Switch, onValueChange = change), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Body(title); if (help != null) Small(help) }; Switch(on, null) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choices(items: List<T>, selected: T?, name: (T) -> String, modifier: Modifier = Modifier, icon: ((T) -> ImageVector)? = null, pick: (T) -> Unit) = Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items.forEach { i -> FilterChip(i == selected, { pick(i) }, { Text(name(i)) }, leadingIcon = icon?.let { f -> { Icon(f(i), null, Modifier.size(18.dp)) } }) }
}

@Composable
fun Ask(title: String, text: String, yes: String, no: String, danger: Boolean = false, close: () -> Unit, content: (@Composable ColumnScope.() -> Unit)? = null, done: () -> Unit) = AlertDialog(close, confirmButton = { TextButton(done) { Text(yes, color = if (danger) bad else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton(close) { Text(no) } }, title = { Text(title) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { if (text.isNotEmpty()) Text(text); content?.invoke(this) } })

@Composable
fun Meter(part: Float, color: Color = MaterialTheme.colorScheme.primary) = Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(color)) }
fun hours(minutes: Int) = "${minutes / 60} h" + if (minutes % 60 == 0) "" else " ${minutes % 60}"

/** Two bars for each month. The labels and the amounts below are text, so nobody depends on the colours. */
@Composable
fun Bars(values: List<Triple<String, Long, Long>>, first: String, second: String, modifier: Modifier = Modifier, selected: Int = values.lastIndex, pick: (Int) -> Unit = {}) {
    val a = MaterialTheme.colorScheme.primary; val b = warn; val line = MaterialTheme.colorScheme.outlineVariant; val most = maxOf(1L, values.maxOfOrNull { maxOf(it.second, it.third) } ?: 1L)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { listOf(first to a, second to b).forEach { (t, c) -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Small(t, modifier = Modifier.padding(start = 6.dp)) } } }
        Row(Modifier.fillMaxWidth().height(150.dp)) {
            values.forEachIndexed { i, (label, x, y) ->
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if (i == selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent).clickable { pick(i) }.semantics { contentDescription = "$label: $first ${Texts.euro(x)}, $second ${Texts.euro(y)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 3.dp, vertical = 4.dp)) {
                        val w = (size.width - 2.dp.toPx()) / 2; drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                        listOf(x to a, y to b).forEachIndexed { k, (v, c) -> val h = size.height * (maxOf(0L, v).toFloat() / most); drawRoundRect(c, Offset(k * (w + 2.dp.toPx()), size.height - h), Size(w, h), CornerRadius(3.dp.toPx())) }
                    }
                    Text(label, fontSize = 11.sp, color = soft, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun Photo(bytes: ByteArray?, title: String, modifier: Modifier = Modifier, missing: String, open: () -> Unit) {
    val bitmap = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }
    Box(modifier.size(96.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = open), contentAlignment = Alignment.Center) { if (bitmap != null) Image(bitmap, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Small(missing, modifier = Modifier.padding(6.dp)) }
}

/** The customer signs with a finger. [done] gets a picture, or null while nothing is drawn. */
@Composable
fun SignaturePad(clear: String, save: String, done: (android.graphics.Bitmap) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }; var size by remember { mutableStateOf(IntSize.Zero) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(190.dp).clip(MaterialTheme.shapes.medium).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium).onSizeChanged { size = it }.semantics { contentDescription = "signature" }
            .pointerInput(Unit) { detectDragGestures(onDragStart = { strokes += listOf(it) }) { change, _ -> change.consume(); if (strokes.isNotEmpty()) strokes[strokes.lastIndex] = strokes.last() + change.position } }) {
            strokes.forEach { s -> drawPath(Path().apply { s.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }, Color(0xFF15181B), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ strokes.clear() }) { Text(clear) }
            Button({
                val b = android.graphics.Bitmap.createBitmap(size.width, size.height, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(android.graphics.Color.WHITE)
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = size.width / 120f; strokeCap = android.graphics.Paint.Cap.ROUND; color = 0xFF15181B.toInt() }
                strokes.forEach { s -> c.drawPath(android.graphics.Path().apply { s.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }, p) }; done(b)
            }, enabled = strokes.sumOf { it.size } > 8) { Text(save) }
        }
    }
}

/** Text that survives turning the phone and being closed by Android. */
@Composable fun remembered(first: String): MutableState<String> = rememberSaveable { mutableStateOf(first) }
@Composable fun rememberedFlag(first: Boolean): MutableState<Boolean> = rememberSaveable { mutableStateOf(first) }
