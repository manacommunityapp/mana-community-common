package com.manacommunity.common.transaction.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceResult {
    private String invoiceNumber;
    private String invoicePdfUrl;
    private String qrCodeData;
    private BigDecimal totalAmount;
    private LocalDate invoiceDate;
    private String status;
}
