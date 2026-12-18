package eg.rafeeq.app.products

import eg.rafeeq.app.datapacks.DataPacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * One pack id for the products catalogue, everywhere. The loader used to
 * ask for "products-egypt" while the registry (and the dashboard manifest
 * it downloads against) knows only "products", so `readText` returned
 * null and every load silently fell back to the bundled asset — a
 * dashboard diff could never reach the screen.
 */
class ProductPackIdTest {

    @Test fun catalogPackIdIsRegistered() {
        assertNotNull(
            "ProductCatalog.PACK_ID must exist in DataPacks.REGISTRY",
            DataPacks.pack(ProductCatalog.PACK_ID),
        )
    }

    @Test fun catalogPackIdIsProducts() {
        assertEquals("products", ProductCatalog.PACK_ID)
    }

    @Test fun registeredAssetMatchesCatalogAsset() {
        assertEquals(
            ProductCatalog.ASSET,
            DataPacks.pack(ProductCatalog.PACK_ID)?.bundledAsset,
        )
    }

    @Test fun registryHasExactlyOneProductsPack() {
        assertEquals(1, DataPacks.REGISTRY.count { it.id == ProductCatalog.PACK_ID })
        assertEquals(
            "no second products pack id may creep back in",
            0,
            DataPacks.REGISTRY.count { it.id == "products-egypt" },
        )
    }
}
