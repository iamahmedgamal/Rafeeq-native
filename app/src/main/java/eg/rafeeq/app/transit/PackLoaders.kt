package eg.rafeeq.app.transit

import android.content.Context
import eg.rafeeq.app.datapacks.DataPacks
import eg.rafeeq.app.transit.busdata.BusDataParser
import eg.rafeeq.app.transit.busdata.BusPack
import eg.rafeeq.app.transit.trainfares.TrainFareTable
import eg.rafeeq.app.transit.trainfares.TrainFaresParser

/**
 * Dashboard-editable row packs read through the data-pack floor: installed
 * diff when present and parseable, bundled asset otherwise, honest empty
 * when neither exists. A dashboard edit to bus lines/fares or train fares
 * therefore lands as a pack diff on the manifest cadence — no new build,
 * no per-screen server read (Ahmed's standing rule).
 */
object PackLoaders {

    fun busPack(context: Context): BusPack {
        val text = DataPacks.readText(context, "bus-data")
            ?: return BusPack(emptyList(), emptyList(), emptyMap(), false, false)
        return runCatching { BusDataParser.parse(text) }
            .getOrElse { BusPack(emptyList(), emptyList(), emptyMap(), false, false) }
    }

    fun trainFares(context: Context): TrainFareTable {
        val text = DataPacks.readText(context, "train-fares")
            ?: return TrainFareTable(emptyList())
        return runCatching { TrainFaresParser.parse(text) }
            .getOrElse { TrainFareTable(emptyList()) }
    }
}
