package in.lekhai.purchaseinvoice.service;

import java.sql.Statement;

/**
 * Masters shared by the purchase invoice integration tests. Shop state is Maharashtra (27); ledger 1 is a Surat
 * (24) supplier by GSTIN, ledger 9 a local supplier by stored state, ledger 13 a supplier with neither.
 */
final class PurchaseInvoiceTestSeed {

    private PurchaseInvoiceTestSeed() {
    }

    static void seed(Statement s) throws Exception {
        s.execute("""
                INSERT INTO state (state_code, state_name, gst_code, type)
                VALUES ('MH','Maharashtra','27','State'), ('GJ','Gujarat','24','State')
                ON CONFLICT DO NOTHING
                """);
        s.execute("INSERT INTO categories (id, name) VALUES (1, 'SAREE')");
        s.execute("INSERT INTO shops (shop_code, firm_name, category_id, state_code) VALUES (1, 'Test Firm', 1, 'MH')");
        s.execute("""
                INSERT INTO account_group (id, name, nature, behaviour, shop_code) VALUES
                (1, 'Sundry Creditors', 'LIABILITY', 'CR', 1), (2, 'Purchase Accounts', 'EXPENSE', 'DR', 1),
                (3, 'Duties & Taxes', 'LIABILITY', 'CR', 1), (4, 'Indirect Expenses', 'EXPENSE', 'DR', 1),
                (5, 'Sundry Debtors', 'ASSET', 'DR', 1)
                """);
        s.execute("""
                INSERT INTO ledger (id, name, account_group_id, opening_balance, opening_balance_type,
                                    gst_in_number, shop_code)
                VALUES (1, 'Surat Silk Mills', 1, 0, 'CR', '24AAACS1234A1Z5', 1),
                       (2, 'Purchase 5%', 2, 0, 'DR', NULL, 1), (3, 'Input CGST 2.5%', 3, 0, 'DR', NULL, 1),
                       (4, 'Input SGST 2.5%', 3, 0, 'DR', NULL, 1), (5, 'Round Off', 4, 0, 'DR', NULL, 1),
                       (6, 'Purchase IGST 5%', 2, 0, 'DR', NULL, 1), (7, 'Input IGST 5%', 3, 0, 'DR', NULL, 1),
                       (8, 'TDS Payable 194Q', 3, 0, 'CR', NULL, 1), (9, 'Local Mill', 1, 0, 'CR', NULL, 1),
                       (10, 'Customer A', 5, 0, 'DR', NULL, 1), (11, 'Input Cess', 3, 0, 'DR', NULL, 1),
                       (12, 'Special Purchase', 2, 0, 'DR', NULL, 1), (13, 'Stateless Supplier', 1, 0, 'CR', NULL, 1)
                """);
        s.execute("INSERT INTO ledger_address (ledger_id, city, state_id, shop_code) VALUES (9, 'Mumbai', 'MH', 1)");
        s.execute("INSERT INTO broker (id, name, shop_code) VALUES (1, 'Ramesh', 1)");
        s.execute("INSERT INTO transport (id, name, shop_code) VALUES (1, 'Shree Travels', 1)");
        s.execute("""
                INSERT INTO purchase_ledger_setting_master (purchase_ledger_id, purchase_type, gst_rate,
                                                            cgst_ledger_id, sgst_ledger_id, igst_ledger_id, shop_code)
                VALUES (2, 'IN_STATE', 5, 3, 4, NULL, 1), (6, 'OUT_STATE', 5, NULL, NULL, 7, 1)
                """);
        s.execute("""
                INSERT INTO general_ledger_setting_master (round_off_ledger_id, tds_ledger_id, input_cess_ledger_id,
                                                           shop_code)
                VALUES (5, 8, 11, 1)
                """);
        s.execute("""
                INSERT INTO custom_voucher_series (voucher_type, series_code, financial_year, prefix, shop_code)
                VALUES ('PURCHASE', 'PUR', '2026-27', 'P/', 1)
                """);
        seedItems(s);
    }

    private static void seedItems(Statement s) throws Exception {
        s.execute("""
                INSERT INTO uom_master (id, unit_name, quantity_code, shop_code)
                VALUES (1, 'Pieces', 'PCS', 1), (2, 'Meter', 'MTR', 1)
                """);
        s.execute("INSERT INTO item_factory_master (id, name, shop_code) VALUES (1, 'Mill A', 1)");
        s.execute("""
                INSERT INTO commodity_master (item_id, item_name, hsn_sac_code, gst_rate, cess_percentage, shop_code)
                VALUES (1, 'Silk', '5007', 5, 0, 1), (2, 'Tobacco cloth', '5208', 5, 1, 1)
                """);
        s.execute("""
                INSERT INTO stock_item_master (id, item_name, item_factory_id, commodity_id, primary_uom_id,
                                               alternate_uom_id, conversion_factor, purchase_price, shop_code)
                VALUES (1, 'Silk Saree', 1, 1, 1, 2, 5.5, 100, 1),
                       (2, 'Silk Fabric', NULL, 1, 2, NULL, NULL, 50, 1),
                       (3, 'Cess Cloth', NULL, 2, 1, NULL, NULL, 0, 1)
                """);
    }
}
