package `in`.karthik.sitepulse.ui

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

internal data class GarageJob(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "", val car: String = "", val phone: String = "",
    val inspection: Boolean = false, val consent: Boolean = false,
    val due: String = "", val contacted: Boolean = false,
    val booking: String = "", val paid: Long = 0, val finished: String = ""
) {
    fun group(today: LocalDate): Int = when {
        finished.isNotEmpty() -> 5
        booking.isNotEmpty() -> 4
        !consent -> 3
        contacted -> 2
        LocalDate.parse(due) < today -> 0
        LocalDate.parse(due) <= today.plusDays(31) -> 1
        else -> 6
    }

    fun valid() = name.isNotBlank() && car.isNotBlank() &&
        (!consent && phone.isBlank() || phone.matches(Regex("[+]?[0-9]{7,15}"))) &&
        runCatching { LocalDate.parse(due) }.isSuccess

    fun canBook(slot: String, jobs: List<GarageJob>, now: LocalDateTime) =
        runCatching { LocalDateTime.parse(slot) > now }.getOrDefault(false) &&
            jobs.none { it.id != id && it.finished.isEmpty() && it.booking == slot }

    fun complete(amount: String, today: LocalDate): GarageJob? {
        if (finished.isNotEmpty() || booking.isEmpty() ||
            !amount.matches(Regex("[0-9]{1,7}([.,][0-9]{1,2})?"))) return null
        return copy(paid = amount.replace(',', '.').toBigDecimal().movePointRight(2).longValueExact(),
            finished = today.toString())
    }

    fun json() = JSONObject().put("id", id).put("name", name).put("car", car)
        .put("phone", phone).put("inspection", inspection).put("consent", consent)
        .put("due", due).put("contacted", contacted).put("booking", booking)
        .put("paid", paid).put("finished", finished)
}

internal fun readGarage(raw: String): List<GarageJob> {
    val array = JSONArray(raw)
    return List(array.length()) { i ->
        with(array.getJSONObject(i)) {
            GarageJob(getString("id"), getString("name"), getString("car"), getString("phone"),
                getBoolean("inspection"), getBoolean("consent"), getString("due"),
                getBoolean("contacted"), getString("booking"), getLong("paid"), getString("finished"))
                .also { require(it.valid()) }
        }
    }
}
