package `in`.karthik.sitepulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DistributionTest {
    private fun at(day: String) = LocalDate.parse(day).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val now = at("2026-12-29")
    private fun order(id: Int, day: String, total: Int, paid: Int = 0, status: String = "Pending", shop: String = "Shop A") =
        """{"id":$id,"shopId":1,"shopName":"$shop","orderDate":${at(day)},"totalAmount":$total,"status":"$status","paymentStatus":"${if (paid >= total) "Paid" else if (paid > 0) "Partially Paid" else "Unpaid"}","paidAmount":$paid,"invoiceNumber":"INV-$id"}"""

    private val orders = """{"1":${order(1, "2026-10-05", 1000, 1000)},"2":${order(2, "2026-11-10", 2000, 500)},"3":${order(3, "2026-12-20", 300)},"4":${order(4, "2026-12-21", 9999, status = "Cancelled")}}"""
    private val items = """[null,{"id":1,"orderId":1,"productName":"Rice","totalPrice":1000},{"id":2,"orderId":2,"productName":"Oil","totalPrice":2000},{"id":3,"orderId":3,"productName":"Rice","totalPrice":300},{"id":4,"orderId":4,"productName":"Tea","totalPrice":9999}]"""
    private val products = """{"1":{"id":1,"name":"Rice","stockQuantity":50},"2":{"id":2,"name":"Oil","stockQuantity":10},"3":{"id":3,"name":"Tea","stockQuantity":0}}"""

    @Test
    fun totals_areRight_andCancelledOrdersDoNotCount() {
        val n = Distribution.read(orders, items, products, now, ZoneOffset.UTC)
        assertEquals(3, n.sales!!.sales); assertEquals(3300.0, n.sales!!.total, 0.0)
        assertEquals(listOf("Oil" to 2000.0, "Rice" to 1300.0), n.sales!!.products)
        assertEquals(2, n.invoices.open); assertEquals(1800.0, n.invoices.openTotal, 0.0)
        // Order 2 is 49 days old, order 3 is 9 days old.
        assertEquals(1, n.invoices.overdue); assertEquals(1500.0, n.invoices.overdueTotal, 0.0); assertEquals(LocalDate.parse("2026-12-10"), n.invoices.oldest)
        assertEquals(listOf("Oil"), n.stock.low); assertEquals(listOf("Tea"), n.stock.empty); assertEquals(3, n.stock.items)
        assertEquals(n.sales, BusinessNumbers.parse(n.sales!!.toJson()))
        assertFalse("Shop A" in n.toString())
    }

    @Test
    fun emptyAndStrangeData_isNotGuessed() {
        val nothing = Distribution.read("null", "null", "null", now, ZoneOffset.UTC)
        assertNull(nothing.sales); assertEquals(0, nothing.invoices.open); assertEquals(0, nothing.stock.items)
        val broken = Distribution.read("""{"1":{"id":1},"2":${order(2, "2026-12-01", 100)}}""", "null", """{"1":{"name":"Rice"}}""", now, ZoneOffset.UTC)
        assertEquals(1, broken.sales!!.sales); assertEquals(1, broken.sales!!.skipped); assertEquals(1, broken.stock.skipped)
        assertTrue("could not be read" in runCatching { Distribution.records("<html>") }.exceptionOrNull()!!.message!!)
    }

    @Test
    fun ordersOfExampleShops_areNamed() = assertEquals(1, Distribution.read("""[${order(0, "2026-12-01", 5, shop = "SuperMart Plaza")},${order(1, "2026-12-01", 5)}]""", "null", "null", now, ZoneOffset.UTC).samples)

    @Test
    fun theLogin_isOnlySentToADatabaseOfGoogle() {
        val page = """const firebaseConfig = { apiKey: "public-key", databaseURL: "https://my-shop-default-rtdb.europe-west1.firebasedatabase.app/", };"""
        assertEquals(Distribution.Place("https://my-shop-default-rtdb.europe-west1.firebasedatabase.app", "public-key"), Distribution.place(page))
        listOf("https://evil.example", "https://a.firebasedatabase.app.evil.example", "http://a.firebaseio.com", "https://a.firebaseio.com/x?y=").forEach { assertFalse(it, Distribution.isFirebase(it)) }
        assertTrue(Distribution.isFirebase("https://my-shop.firebaseio.com"))
        assertNull(Distribution.place("<html>Hello</html>"))
    }
}
