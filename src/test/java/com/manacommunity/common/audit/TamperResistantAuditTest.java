package com.manacommunity.common.audit;

import com.manacommunity.common.enums.AuditAction;
import com.manacommunity.common.enums.AuditModule;
import com.manacommunity.common.model.AuditLog;
import com.manacommunity.common.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class TamperResistantAuditTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private TamperResistantAuditService auditService;

    @InjectMocks
    private AuditIntegrityVerifier verifier;

    private List<AuditLog> auditDatabase;

    @BeforeEach
    void setUp() {
        auditDatabase = new ArrayList<>();
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(invocation -> {
            AuditLog log = invocation.getArgument(0);
            log.setId((long) (auditDatabase.size() + 1));
            auditDatabase.add(log);
            return log;
        });
        when(auditLogRepository.findTopByTenantIdOrderBySequenceNumberDesc("COMMUNITY_101")).thenAnswer(invocation -> {
            if (auditDatabase.isEmpty()) return Optional.empty();
            return Optional.of(auditDatabase.get(auditDatabase.size() - 1));
        });
        when(auditLogRepository.findByTenantIdOrderBySequenceNumberAsc("COMMUNITY_101")).thenAnswer(invocation -> auditDatabase);
    }

    @Test
    void testSequentialAuditRecordsMaintainValidCryptographicChain() {
        // 1. Record Vote
        AuditLog voteLog = auditService.record("COMMUNITY_101", AuditAction.VOTE_CAST, AuditModule.GOVERNANCE,
                "VOTE", "VOTE_401", "{\"choice\":null}", "{\"choice\":\"APPROVE_RESOLUTION_12\"}", "mana-governance", "/api/v1/votes/cast");
        assertNotNull(voteLog);
        assertEquals(1L, voteLog.getSequenceNumber());
        assertNotNull(voteLog.getRecordHash());

        // 2. Record Payment
        AuditLog payLog = auditService.record("COMMUNITY_101", AuditAction.PAYMENT_COMPLETED, AuditModule.FINANCE,
                "PAYMENT", "PAY_8921", "{\"status\":\"PENDING\"}", "{\"status\":\"SUCCESS\",\"amount\":4500}", "mana-finance", "/api/v1/payments/verify");
        assertNotNull(payLog);
        assertEquals(2L, payLog.getSequenceNumber());
        assertEquals(voteLog.getRecordHash(), payLog.getPrevHash()); // Hash chained!

        // 3. Record Auction Bid
        AuditLog bidLog = auditService.record("COMMUNITY_101", AuditAction.AUCTION_BID_PLACED, AuditModule.SPORTS,
                "AUCTION_BID", "BID_77", "{\"currentBid\":10000}", "{\"currentBid\":12000,\"bidderId\":5}", "mana-sports", "/api/v1/auction/bid");
        assertNotNull(bidLog);
        assertEquals(3L, bidLog.getSequenceNumber());
        assertEquals(payLog.getRecordHash(), bidLog.getPrevHash());

        // 4. Verify Entire Chain
        AuditVerificationResult result = verifier.verifyChain("COMMUNITY_101");
        assertTrue(result.isValid());
        assertEquals(3L, result.getTotalRecordsVerified());
        assertNull(result.getTamperedRecordId());
    }

    @Test
    void testTamperDetectionWhenDatabaseRowIsAltered() {
        // 1. Insert 2 audit records
        auditService.record("COMMUNITY_101", AuditAction.PAYMENT_COMPLETED, AuditModule.FINANCE,
                "PAYMENT", "PAY_1", "{}", "{\"amount\":5000}", "mana-finance", "/pay");
        auditService.record("COMMUNITY_101", AuditAction.REFUND_PROCESSED, AuditModule.FINANCE,
                "REFUND", "REF_1", "{}", "{\"refundAmount\":5000}", "mana-finance", "/refund");

        // 2. Simulate direct database tampering on record #1 (e.g., hacker altered amount to 50)
        AuditLog tamperedLog = auditDatabase.get(0);
        tamperedLog.setNewValue("{\"amount\":50}"); // Tampered!

        // 3. Run Integrity Verifier
        AuditVerificationResult result = verifier.verifyChain("COMMUNITY_101");
        assertFalse(result.isValid());
        assertEquals("PAYLOAD_TAMPERED_HASH_MISMATCH", result.getFailureReason());
        assertEquals(1L, result.getTamperedRecordId());
    }
}
