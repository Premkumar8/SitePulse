package `in`.karthik.sitepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import `in`.karthik.sitepulse.data.ApiExpectation
import `in`.karthik.sitepulse.data.RestaurantProfiles
import `in`.karthik.sitepulse.data.SiteProfile

private class ApiDraft(api: ApiExpectation?) {
    var path by mutableStateOf(api?.path ?: "/api/")
    var label by mutableStateOf(api?.label ?: "")
    var failure by mutableStateOf(api?.failureSummary ?: "")
    var isList by mutableStateOf(api?.expectArray ?: true)
    var minimum by mutableStateOf((api?.minRecords ?: 1).toString())
    var fields by mutableStateOf(api?.requiredFields?.joinToString(", ") ?: "")
    var maxMs by mutableStateOf((api?.maxResponseMs ?: 3000).toString())
    var weight by mutableStateOf((api?.weight ?: 30).toString())

    fun toApi(): ApiExpectation? {
        val name = label.trim()
        val minRecords = minimum.toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val limit = maxMs.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val points = weight.toIntOrNull()?.takeIf { it in 0..100 } ?: return null
        if (name.isEmpty() || !path.trim().startsWith("/")) return null
        return ApiExpectation(
            path = path.trim(),
            label = name,
            failureSummary = failure.trim().ifEmpty { "$name unavailable" },
            expectArray = isList,
            minRecords = minRecords,
            requiredFields = fields.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            maxResponseMs = limit,
            weight = points,
        )
    }
}

/** Edits what "working" means for one website. */
@Composable
fun ProfileEditor(profile: SiteProfile, onSave: (SiteProfile) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(profile.expectedHomepageText ?: "") }
    var slowMs by remember { mutableStateOf(profile.slowHomepageMs.toString()) }
    var loginExpected by remember { mutableStateOf(profile.loginPageExpected) }
    var products by remember { mutableStateOf(profile.minProducts.takeIf { it > 0 }?.toString() ?: "") }
    val apis = remember { mutableStateListOf<ApiDraft>().apply { addAll(profile.apis.map { ApiDraft(it) }) } }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Checks for ${profile.name}")
        Panel {
            PanelTitle("Homepage")
            Field("Text that must be on the page (optional)", text) { text = it }
            Field("Slow after (ms)", slowMs, number = true) { slowMs = it }
            SwitchRow("This app opens on a login page", loginExpected) { loginExpected = it }
            Field("Products that must be visible in screenshots (optional)", products, number = true) { products = it }
        }
        apis.forEach { api ->
            Panel {
                PanelTitle(api.label.ifBlank { "New API check" })
                Field("Path", api.path) { api.path = it }
                Field("Name", api.label) { api.label = it }
                Field("Message when it fails (optional)", api.failure) { api.failure = it }
                SwitchRow("Returns a list of records", api.isList) { api.isList = it }
                Field(if (api.isList) "Minimum records" else "Minimum fields", api.minimum, number = true) { api.minimum = it }
                Field("Required fields, separated by commas", api.fields) { api.fields = it }
                Field("Slow after (ms)", api.maxMs, number = true) { api.maxMs = it }
                Field("Score points lost when it fails (0–100)", api.weight, number = true) { api.weight = it }
                TextButton(onClick = { apis.remove(api) }) { Text(tr("Remove this check"), color = Palette.Coral) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { apis.add(ApiDraft(null)) }) { Text(tr("Add API check")) }
            if (apis.isEmpty()) {
                OutlinedButton(onClick = { apis.addAll(RestaurantProfiles.restaurantApis().map { ApiDraft(it) }) }) {
                    Text(tr("Use restaurant checks"))
                }
            }
        }
        error?.let { BodyText(it, Palette.Coral) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val built = apis.map { it.toApi() }
                val slow = slowMs.toLongOrNull()?.takeIf { it > 0 }
                val names = built.mapNotNull { it?.label }
                when {
                    products.isNotBlank() && products.toIntOrNull()?.let { it in 0..100 } != true -> error = "Enter 0 to 100 visible products."
                    slow == null -> error = "Enter a number of milliseconds for the homepage."
                    built.any { it == null } -> error = "Each API check needs a name, a path starting with / and valid numbers."
                    names.toSet().size != names.size -> error = "Give each API check a different name."
                    else -> onSave(
                        profile.copy(
                            expectedHomepageText = text.trim().ifEmpty { null },
                            slowHomepageMs = slow,
                            loginPageExpected = loginExpected,
                            minProducts = products.toIntOrNull() ?: 0,
                            apis = built.filterNotNull(),
                        )
                    )
                }
            }) { Text(tr("Save")) }
            TextButton(onClick = onCancel) { Text(tr("Cancel")) }
        }
    }
}

@Composable
fun Field(label: String, value: String, number: Boolean = false, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(tr(label)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
    modifier = Modifier.fillMaxWidth(),
)

@Composable
fun SecretField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(tr(label)) }, singleLine = true,
    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
)
