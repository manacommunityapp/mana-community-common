package com.manacommunity.common.dto;

import com.manacommunity.common.enums.PaymentMode;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PaymentRequest {
    private PaymentMode paymentMode;
    private String paymentReference;
    private LocalDateTime paidAt;
}
