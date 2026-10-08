package com.manacommunity.common.tenant;

import com.manacommunity.common.dto.OrganizationDto;
import com.manacommunity.common.model.TenantBaseEntity;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Layer 1: Hierarchical Multi-Tenancy Common Domain & Context Tests")
class HierarchicalMultiTenancyCommonTest {

    @BeforeEach
    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Nested
    @DisplayName("TenantContext Lifecycle & Hierarchy")
    class TenantContextTests {

        @Test
        @DisplayName("Stores and returns hierarchical tenancy context")
        void setsAndGetsTenantContext() {
            TenantContext.setTenant(101L, 502L);

            assertThat(TenantContext.getOrganizationId()).isEqualTo(101L);
            assertThat(TenantContext.getCommunityId()).isEqualTo(502L);
            assertThat(TenantContext.getTenantId()).isEqualTo("community_502");
        }

        @Test
        @DisplayName("Returns default organization ID and schema when empty")
        void returnsDefaultsWhenUnset() {
            TenantContext.clear();

            assertThat(TenantContext.getOrganizationId()).isEqualTo(TenantContext.DEFAULT_ORG_ID);
            assertThat(TenantContext.getCommunityId()).isNull();
            assertThat(TenantContext.getTenantId()).isEqualTo(TenantContext.DEFAULT_SCHEMA);
        }

        @Test
        @DisplayName("Parses legacy community_X tenant string")
        void parsesLegacyTenantFormat() {
            TenantContext.setTenantId("community_888");

            assertThat(TenantContext.getCommunityId()).isEqualTo(888L);
            assertThat(TenantContext.getTenantId()).isEqualTo("community_888");
        }

        @Test
        @DisplayName("AutoCloseable clears context automatically")
        void autoCloseableCleansUpContext() {
            try (TenantContext ctx = TenantContext.builder().organizationId(700L).communityId(800L).build()) {
                TenantContext.setContext(ctx);
                assertThat(TenantContext.getOrganizationId()).isEqualTo(700L);
                assertThat(TenantContext.getCommunityId()).isEqualTo(800L);
            }

            assertThat(TenantContext.getCommunityId()).isNull();
            assertThat(TenantContext.getOrganizationId()).isEqualTo(TenantContext.DEFAULT_ORG_ID);
        }
    }

    @Nested
    @DisplayName("TenantFilter HTTP Header Extraction")
    class TenantFilterTests {

        private final TenantFilter filter = new TenantFilter();

        @Test
        @DisplayName("Extracts X-Organization-Id and X-Community-Id and cleans up after request")
        void extractsHierarchicalHeaders() throws ServletException, IOException {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(TenantFilter.ORG_HEADER, "300");
            request.addHeader(TenantFilter.COMMUNITY_HEADER, "450");
            MockHttpServletResponse response = new MockHttpServletResponse();

            AtomicReference<Long> capturedOrgId = new AtomicReference<>();
            AtomicReference<Long> capturedCommunityId = new AtomicReference<>();

            FilterChain chain = (req, res) -> {
                capturedOrgId.set(TenantContext.getOrganizationId());
                capturedCommunityId.set(TenantContext.getCommunityId());
            };

            filter.doFilter(request, response, chain);

            assertThat(capturedOrgId.get()).isEqualTo(300L);
            assertThat(capturedCommunityId.get()).isEqualTo(450L);
            // Verify context cleaned up after filter execution
            assertThat(TenantContext.getCommunityId()).isNull();
        }

        @Test
        @DisplayName("Falls back to legacy X-Tenant-ID header when X-Community-Id is absent")
        void fallsBackToLegacyHeader() throws ServletException, IOException {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader(TenantFilter.LEGACY_TENANT_HEADER, "community_999");
            MockHttpServletResponse response = new MockHttpServletResponse();

            AtomicReference<Long> capturedCommunityId = new AtomicReference<>();

            FilterChain chain = (req, res) -> {
                capturedCommunityId.set(TenantContext.getCommunityId());
            };

            filter.doFilter(request, response, chain);

            assertThat(capturedCommunityId.get()).isEqualTo(999L);
            assertThat(TenantContext.getCommunityId()).isNull();
        }
    }

    @Nested
    @DisplayName("TenantBaseEntity & OrganizationDto")
    class ModelAndDtoTests {

        static class SampleEntity extends TenantBaseEntity {
            private String name;
        }

        @Test
        @DisplayName("@PrePersist populates organizationId and communityId from TenantContext")
        void prePersistPopulatesTenantContext() {
            TenantContext.setTenant(15L, 25L);

            SampleEntity entity = new SampleEntity();
            assertThat(entity.getOrganizationId()).isNull();
            assertThat(entity.getCommunityId()).isNull();

            entity.populateTenantContext();

            assertThat(entity.getOrganizationId()).isEqualTo(15L);
            assertThat(entity.getCommunityId()).isEqualTo(25L);
        }

        @Test
        @DisplayName("@PrePersist preserves explicitly set IDs")
        void prePersistPreservesExplicitIds() {
            TenantContext.setTenant(15L, 25L);

            SampleEntity entity = new SampleEntity();
            entity.setOrganizationId(99L);
            entity.setCommunityId(88L);

            entity.populateTenantContext();

            assertThat(entity.getOrganizationId()).isEqualTo(99L);
            assertThat(entity.getCommunityId()).isEqualTo(88L);
        }

        @Test
        @DisplayName("OrganizationDto builds and validates properties")
        void organizationDtoStructure() {
            OrganizationDto dto = OrganizationDto.builder()
                    .id(1L)
                    .name("DLF Limited")
                    .code("DLF")
                    .tier("ENTERPRISE")
                    .active(true)
                    .build();

            assertThat(dto.getId()).isEqualTo(1L);
            assertThat(dto.getName()).isEqualTo("DLF Limited");
            assertThat(dto.getCode()).isEqualTo("DLF");
            assertThat(dto.getTier()).isEqualTo("ENTERPRISE");
            assertThat(dto.getActive()).isTrue();
        }
    }
}
