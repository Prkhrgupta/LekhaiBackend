package in.lekhai.purchaseinvoice.service;

/**
 * Trims optional free-text fields: blank becomes null, over-length is a 400.
 */
final class PurchaseInvoiceText {

    private PurchaseInvoiceText() {
    }

    static String optional(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw PurchaseInvoiceErrors.badRequest(field + " must be at most " + max + " characters");
        }
        return trimmed;
    }
}
