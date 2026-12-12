package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.orders.ITEM_CATEGORIES_TYPE
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_crypto_holding
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retail_item_categories
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retail_order
import app.tandemforactual.ui.generated.resources.sync_history_noun_ext_retail_order_format
import kotlin.test.Test
import kotlin.test.assertEquals

class ExtensionNounsTest {
    @Test
    fun coinsAndStoreOrdersAreNamedInChangeHistory() {
        assertEquals(Res.plurals.sync_history_noun_ext_crypto_holding, extensionNoun(CryptoHolding.TYPE))
        assertEquals(Res.plurals.sync_history_noun_ext_retail_order, extensionNoun(RetailOrder.TYPE))
        assertEquals(Res.plurals.sync_history_noun_ext_retail_order_format, extensionNoun(OrderColumnMapping.TYPE))
        assertEquals(Res.plurals.sync_history_noun_ext_retail_item_categories, extensionNoun(ITEM_CATEGORIES_TYPE))
    }
}
