package eg.rafeeq.app.offices

import android.content.Context
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.Offices
import eg.rafeeq.app.services.ServiceCatalog

/**
 * Which catalogue services a directory category actually covers.
 *
 * Two existing maps answer this and neither is complete on its own: [OfficeCats] goes service → category and knows
 * civil, traffic and tax, while [Offices.kindFor] goes service → office kind and knows insurance, passport, notary and
 * civil as well. The union is what the directory needs, and it is a union rather than a third list because a third
 * list is a third thing to drift.
 *
 * A category the catalogue does not cover returns nothing. That is a real answer, not a failure: the directory holds
 * labour, health, school and utility offices that the service catalogue has no record for, and the card says the fee
 * is not published for that category instead of borrowing a neighbouring one.
 */
object OfficeServices {

    fun forCat(context: Context, cat: String): List<GovernmentService> {
        if (cat.isBlank()) return emptyList()
        val catalogue = runCatching { ServiceCatalog.load(context) }.getOrDefault(emptyList())
        return catalogue
            .filter { service -> OfficeCats.catFor(service.id) == cat || Offices.kindFor(service.id, service.name)?.key == cat }
            .sortedBy { it.name }
    }
}
