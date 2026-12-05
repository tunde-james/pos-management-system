package com.devtunde.posbackend.order.api;

import com.devtunde.posbackend.payments.api.GatewayVerifyStatus;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReceiptProfileApiTests extends AbstractPaymentsTest {

    private record ProfileSale(String orderPublicId, ManagedStore store, TillOperator cashier) {
    }

    private ProfileSale sale(boolean taxExempt, int quantity, String method, String extras) throws Exception {

        ManagedStore store = seedStore("Receipt Profile Store " + UUID.randomUUID());
        TillOperator cashier = employ(store.storeId(), "CASHIER", "Profile Ringr");
        openSession(cashier.token());
        String category = createCategoryAsAdmin("Receipt Profile Category " + UUID.randomUUID());
        String product = taxExempt
                ? listProductAsTaxExempt(store, category, "Profile Rice", "15000.00", "12000.00")
                : listProductAs(store, category, "Profile Milk", "15000.00", "12000.00");
        stockAs(store, product, 10);

        MvcResult result = checkout(cashier.token(), checkoutBody(line(product, quantity), method, extras));
        if (result.getResponse().getStatus() != 201) {
            throw new IllegalStateException(
                    "expected 201 checkout, got " + result.getResponse().getStatus());
        }

        return new ProfileSale(jsonOf(result).get("publicId").asText(), store, cashier);
    }

    private ProfileSale gatewaySale() throws Exception {

        ManagedStore store = seedStore("Receipt Profile Gateway Store " + UUID.randomUUID());
        TillOperator cashier = employ(store.storeId(), "CASHIER", "Gateway Ringr");
        openSession(cashier.token());
        String category = createCategoryAsAdmin("Receipt Profile Gateway Category" + UUID.randomUUID());
        String product = listProductAs(store, category, "Gateway Milk", "15000.00", "12000.00");
        stockAs(store, product, 10);

        MvcResult slip = pendingCheckout(cashier.token(), line(product, 1), "TRANSFER", "PAYSTACK");
        if (slip.getResponse().getStatus() != 202) {
            throw new IllegalStateException(
                    "expected 202 slip, got " + slip.getResponse().getStatus());
        }
        String orderPublicId = jsonOf(slip).get("publicId").asText();

        stubVerify(GatewayVerifyStatus.SUCCESS, null);
        MvcResult paid = verifyOrder(cashier.token(), orderPublicId);
        if (paid.getResponse().getStatus() != 200) {
            throw new IllegalStateException(
                    "expected 200 verify, got " + paid.getResponse().getStatus());
        }

        return new ProfileSale(orderPublicId, store, cashier);
    }

    private JsonNode receipt(String token, String orderPublicId) throws Exception {

        MvcResult result = mockMvc.perform(
                        get("/api/v1/orders/" + orderPublicId + "/receipt").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        return jsonOf(result);
    }

    @Test
    @DisplayName("A taxable line carries its VAT note and the total line")
    void taxableLineCarriesVatNoteAndTotal() throws Exception {

        ProfileSale s = sale(false, 2, "CASH", "");
        JsonNode r = receipt(adminToken(), s.orderPublicId());

        assertThat(r.get("lines").get(0).get("vatIncluded").asText()).isEqualTo("VAT (7.5%) included: ₦1674.42");
        assertThat(r.get("vatTotal").asText()).isEqualTo("VAT included in total: ₦1674.42");

        assertThat(r.get("tillNo").asText()).matches("T-\\d{6}");

        assertThat(r.get("receiptNo").asText()).startsWith("O-");
    }

    @Test
    @DisplayName("An exempt line carries no VAT note at all")
    void exemptLineCarriesNoVatNote() throws Exception {

        ProfileSale s = sale(true, 1, "CASH", "");
        JsonNode r = receipt(adminToken(), s.orderPublicId());

        assertThat(r.get("lines").get(0).get("vatIncluded").isNull()).isTrue();

        assertThat(r.get("vatTotal").isNull()).isTrue();
    }

    @Test
    @DisplayName("A mixed order sums the per-line VAT")
    void mixedOrderSumsPerLineVat() throws Exception {

        ManagedStore store = seedStore("Receipt Profile Mixed Store " + UUID.randomUUID());
        TillOperator cashier = employ(store.storeId(), "CASHIER", "Mixed Ringr");
        openSession(cashier.token());
        String category = createCategoryAsAdmin("Receipt Profile Mixed Category " + UUID.randomUUID());
        String milk = listProductAs(store, category, "Mixed Milk", "15000.00", "12000.00");
        String rice = listProductAsTaxExempt(store, category, "Mixed Rice", "15000.00", "12000.00");
        stockAs(store, milk, 10);
        stockAs(store, rice, 10);

        MvcResult result = checkout(cashier.token(), checkoutBody(line(milk, 1) + ", " + line(rice, 1), "CASH", ""));
        String orderPublicId = jsonOf(result).get("publicId").asText();

        JsonNode r = receipt(adminToken(), orderPublicId);
        JsonNode milkLine = r.get("lines").get(0);
        JsonNode riceLine = r.get("lines").get(1);

        assertThat(milkLine.get("vatIncluded").asText()).isEqualTo("VAT (7.5%) included: ₦837.21");

        assertThat(riceLine.get("vatIncluded").isNull()).isTrue();

        assertThat(r.get("vatTotal").asText()).isEqualTo("VAT included in total: ₦837.21");
    }

    @Test
    @DisplayName("A cash tendered renders tendered and change in naira")
    void tenderedAndChangeRenderForCash() throws Exception {

        ProfileSale s = sale(false, 2, "CASH", ", \"cashTendered\": 2500000");
        JsonNode r = receipt(adminToken(), s.orderPublicId());

        assertThat(r.get("tendered").asText()).isEqualTo("₦25000.00");

        assertThat(r.get("change").asText()).isEqualTo("₦1000.00");
    }

    @Test
    @DisplayName("Exact-change cash hides tendered and change")
    void exactChangeHidesTenderedAndChange() throws Exception {

        ProfileSale s = sale(false, 2, "CASH", "");
        JsonNode r = receipt(adminToken(), s.orderPublicId());

        assertThat(r.get("tendered").isNull()).isTrue();
        assertThat(r.get("change").isNull()).isTrue();
    }

    @Test
    @DisplayName("A gateway order carries no tendered fields")
    void gatewayOrderCarriesNoTenderedFields() throws Exception {

        ProfileSale s = gatewaySale();
        JsonNode r = receipt(s.cashier.token(), s.orderPublicId());

        assertThat(r.get("tendered").isNull()).isTrue();
        assertThat(r.get("change").isNull()).isTrue();

        assertThat(r.get("lines").get(0).get("vatIncluded").asText()).startsWith("VAT (7.5%) included:");
    }

    @Test
    @DisplayName("RC and TIN print when the store carries them")
    void rcAndTinPrintWhenPresent() throws Exception {

        ProfileSale s = sale(false, 1, "CASH", "");

        mockMvc.perform(put("/api/v1/stores/" + s.store.storeId())
                        .header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rcNumber\": \"123456\", \"tin\": \"12345678-00001\"}"))
                .andExpect(status().isOk());

        JsonNode r = receipt(adminToken(), s.orderPublicId());

        assertThat(r.get("rcNumber").asText()).isEqualTo("123456");

        assertThat(r.get("tin").asText()).isEqualTo("12345678-00001");
    }

    @Test
    @DisplayName("RC and TIN are omitted when the store has none")
    void rcAndTinOmittedWhenAbsent() throws Exception {

        ProfileSale s = sale(false, 1, "CASH", "");
        JsonNode r = receipt(adminToken(), s.orderPublicId());

        assertThat(r.get("rcNumber").isNull()).isTrue();
        assertThat(r.get("tin").isNull()).isTrue();
    }

    @Test
    @DisplayName("Till numbers are unique per session")
    void tillNumberIsUniquePerSession() throws Exception {

        ManagedStore store = seedStore("Receipt Profile Till Store " + UUID.randomUUID());
        TillOperator first = employ(store.storeId(), "CASHIER", "Till Ringr One");
        TillOperator second = employ(store.storeId(), "CASHIER", "Till Ringr Two");
        openSession(first.token());
        String category = createCategoryAsAdmin("Receipt Profile Till Category " + UUID.randomUUID());
        String product = listProductAs(store, category, "Till Milk", "15000.00", "12000.00");
        stockAs(store, product, 10);

        String firstOrder = jsonOf(checkout(first.token(), checkoutBody(line(product, 1), "CASH", "")))
                .get("publicId")
                .asText();

        openSession(second.token());
        String secondOrder = jsonOf(checkout(second.token(), checkoutBody(line(product, 1), "CASH", "")))
                .get("publicId")
                .asText();

        JsonNode firstReceipt = receipt(adminToken(), firstOrder);
        JsonNode secondReceipt = receipt(adminToken(), secondOrder);

        assertThat(firstReceipt.get("tillNo").asText()).matches("T-\\d{6}");

        assertThat(secondReceipt.get("tillNo").asText()).matches("T-\\d{6}");

        assertThat(firstReceipt.get("tillNo").asText()).isNotEqualTo(secondReceipt.get("tillNo").asText());
    }

    @Test
    @DisplayName("Per-line VAT rounds half-up to whole kobo")
    void roundingIsHalfUpPerLine() throws Exception {

        ProfileSale s = sale(false, 3, "CASH", "");
        JsonNode r = receipt(adminToken(), s.orderPublicId());

        // 3,600,000 x 7.5 / 107.5 = 251,162.79 -> 251,163 kobo

        assertThat(r.get("lines").get(0).get("vatIncluded").asText()).isEqualTo("VAT (7.5%) included: ₦2511.63");
    }

    @Test
    @DisplayName("A taxable line that rounds to zero VAT still prints its note")
    void zeroRoundingTaxableLineStillPrintsNote() throws
            Exception {

        ManagedStore store = seedStore("Receipt Profile Penny Store " + UUID.randomUUID());
        TillOperator cashier = employ(store.storeId(), "CASHIER", "Penny Ringr");
        openSession(cashier.token());
        String category = createCategoryAsAdmin("Receipt Profile Penny Category " + UUID.randomUUID());
        String product = listProductAs(store, category, "Penny Milk", "15000.00", "0.01");
        stockAs(store, product, 10);

        MvcResult result = checkout(cashier.token(), checkoutBody(line(product, 1), "CASH", ""));

        if (result.getResponse().getStatus() != 201) {
            throw new IllegalStateException("expected 201 checkout, got " + result.getResponse().getStatus());
        }

        String orderPublicId = jsonOf(result).get("publicId").asText();

        JsonNode r = receipt(adminToken(), orderPublicId);

        // 1 kobo x 7.5 / 107.5 = 0.07 -> 0 kobo, but the line IS taxable
        assertThat(r.get("lines").get(0).get("vatIncluded").asText()).isEqualTo("VAT (7.5%) included: ₦0.00");
        assertThat(r.get("vatTotal").asText()).isEqualTo("VAT included in total: ₦0.00");
    }
}
