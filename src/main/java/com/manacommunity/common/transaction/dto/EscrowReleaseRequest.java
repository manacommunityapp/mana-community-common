package com.manacommunity.common.transaction.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EscrowReleaseRequest {

    @NotBlank(message = "Intent ID or Escrow ID is required")
    private String intentId;

    private String verificationCode; // OTP or gate verification code
    private String verifiedBy;
    private BigDecimal releaseAmount; // Optional partial release, null for 100%
    private List<PaymentSplit> finalSplits;
    private String releaseReason;
}
