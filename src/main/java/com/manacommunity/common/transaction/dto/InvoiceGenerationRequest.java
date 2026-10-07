package com.manacommunity.common.transaction.dto;

import com.manacommunity.common.transaction.enums.TransactionDomain;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceGenerationRequest {

    private TransactionDomain domain;
    private String orderReferenceId;
    private String intentId;
    private Long communityId;

    private Long billedToId;
    private String billedToName;
    private String billedToAddress;
    private String billedToGstin;

    private Long billedFromId;
    private String billedFromName;
    private String billedFromGstin;

    private LocalDate invoiceDate;
    private LocalDate dueDate;

    private List<InvoiceItemDto> lineItems;
    private TaxBreakdownDto taxBreakdown;
    private BigDecimal totalAmount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvoiceItemDto {
        private String itemCode;
        private String description;
        private String hsnSacCode;
        private BigDecimal quantity;
        private BigDecimal unitPrice;
        private BigDecimal totalAmount;
        private BigDecimal taxRate;
    }
}
