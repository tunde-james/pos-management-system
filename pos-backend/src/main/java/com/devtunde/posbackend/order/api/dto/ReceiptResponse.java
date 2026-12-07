package com.devtunde.posbackend.order.api.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ReceiptResponse(
        String receiptNo,
        String tillNo,
        String storeName,
        String address,
        String rcNumber,
        String tin,
        String cashierName,
        String paymentMethod,
        LocalDateTime paidAt,
        String total,
        String tendered,
        String change,
        String vatTotal,
        List<Line> lines) {

    public record Line(String name, int quantity, String amount, String vatIncluded) {
    }
}
