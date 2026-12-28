package com.music.musicflame

import com.music.musicflame.data.KofiProduct
import com.music.musicflame.data.LicenseRepository
import com.music.musicflame.data.LicenseRepository.Companion.ALL_ITEMS_ID
import com.music.musicflame.data.PaymentCatalog
import com.music.musicflame.ui.components.EqualizerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas del catálogo de pago: un error aquí cobra de más o deja a alguien sin lo que compró. */
class LicenseCatalogTest {

    private val products = LicenseRepository.KOFI_PRODUCTS
    private val itemIds = PaymentCatalog.ITEMS.map { it.id }

    @Test
    fun catalogIdsAreUnique() {
        assertEquals(itemIds.size, itemIds.toSet().size)
    }

    @Test
    fun everyPaidItemIsSoldByExactlyOneProduct() {
        for (id in itemIds) {
            val sellers = products.filter { id in it.catalogIds }
            assertEquals("Productos que venden $id", 1, sellers.size)
        }
    }

    @Test
    fun productsOnlySellItemsThatExist() {
        for (p in products) for (id in p.catalogIds) {
            assertTrue("${p.name} vende un id desconocido: $id", id == ALL_ITEMS_ID || id in itemIds)
        }
    }

    @Test
    fun freeItemsAreNeverSold() {
        for (id in LicenseRepository.FREE_ITEM_IDS) {
            assertTrue(id !in itemIds)
            assertNull(LicenseRepository.checkoutUrlFor(id))
            assertNull(LicenseRepository.productFor(id))
        }
    }

    @Test
    fun productCodesArePresentAndUnique() {
        val codes = products.map { it.code }
        codes.forEach { assertNotNull(it) }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun codeIsTheLastPartOfTheKofiLink() {
        fun code(url: String?) = KofiProduct("x", url, emptyList()).code
        assertEquals("abc123", code("https://ko-fi.com/s/abc123"))
        assertEquals("abc123", code("https://ko-fi.com/s/abc123?ref=app"))
        assertEquals("abc123", code("https://ko-fi.com/s/abc123/"))
        assertNull(code("https://ko-fi.com/s/"))
        assertNull(code("https://ko-fi.com/shimuronaga"))
        assertNull(code(null))
    }

    @Test
    fun productForNeverReturnsTheBundle() {
        for (id in itemIds) {
            val p = LicenseRepository.productFor(id)!!
            assertTrue(ALL_ITEMS_ID !in p.catalogIds)
            assertEquals(p.url, LicenseRepository.checkoutUrlFor(id))
        }
        assertNull(LicenseRepository.productFor("no_existe"))
    }

    @Test
    fun missingPriceFallsBackToTheCatalogSum() {
        val pack = KofiProduct("x", null, listOf("pro_eq_10band", "vinyl_widget"))
        assertEquals(20 + PaymentCatalog.PRICE_PER_ITEM_MXN, LicenseRepository.productPriceMxn(pack))
        val all = KofiProduct("y", null, listOf(ALL_ITEMS_ID))
        assertEquals(PaymentCatalog.TOTAL_PRICE_MXN, LicenseRepository.productPriceMxn(all))
    }

    @Test
    fun bundleNeverCostsMoreThanBuyingEverythingSeparately() {
        val separate = products.filter { ALL_ITEMS_ID !in it.catalogIds }
            .sumOf { LicenseRepository.productPriceMxn(it) }
        assertTrue(LicenseRepository.buyAllPriceMxn() <= separate)
    }

    @Test
    fun everyPaidEqualizerStyleCanBeBought() {
        for (style in EqualizerStyle.entries) {
            val id = style.catalogId ?: continue
            assertTrue("$style usa un id fuera del catálogo", id in itemIds)
            assertNotNull(LicenseRepository.checkoutUrlFor(id))
        }
    }
}
