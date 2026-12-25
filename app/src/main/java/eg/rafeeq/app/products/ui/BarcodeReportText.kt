package eg.rafeeq.app.products.ui

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.products.ProductReporter
import eg.rafeeq.app.products.ProductSheetLogic

/**
 * The barcode report's two vocabularies, in one place.
 *
 * The report is offered from two screens now - the unknown-barcode card and the scan result the person is
 * standing on (main, 25 Dec) - and a second copy of these `when` blocks is how the two would start telling people
 * different things about the same send. The outcome names and the sentences are the card's own, unchanged.
 */
internal fun barcodeReportState(outcome: ProductReporter.Outcome): String = when (outcome) {
    ProductReporter.Outcome.Sent -> "sent"
    ProductReporter.Outcome.Already -> "already"
    ProductReporter.Outcome.SignIn -> "signin"
    ProductReporter.Outcome.Limit -> "limit"
    ProductReporter.Outcome.Failed -> "failed"
}

/** The sentence under the button for [state], or null when there is nothing to say yet. */
internal fun barcodeReportMessage(state: String): String? = when (state) {
    "sending" -> ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SENDING)
    "sent" -> ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SENT)
    "already" -> ProductsSearchAssistantChrome.tr("الباركود ده مبلغ عنه قبل كده وهو في قائمة المراجعة.")
    "signin" -> ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_SIGNIN)
    "limit" -> ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_LIMIT)
    "failed" -> ProductsSearchAssistantChrome.tr(ProductSheetLogic.REPORT_FAILED)
    else -> null
}
