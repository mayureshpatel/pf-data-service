package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupDto;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupPageDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDescriptionDto;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionDescriptionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link TransactionDescriptionService}: the description picker's delegation and the
 * Unlinked tab's grouping, paging and unlinked count (moved from {@code TransactionServiceTest} in
 * PF-994).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TransactionDescriptionService Unit Tests")
class TransactionDescriptionServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private TransactionDescriptionRepository transactionDescriptionRepository;

    @InjectMocks
    private TransactionDescriptionService transactionDescriptionService;

    /** {@code getDescriptions} hands the user id, filters and page straight to the repository. */
    @Nested
    @DisplayName("getDescriptions")
    class GetDescriptionsTests {
        @Test
        @DisplayName("should delegate to the repository with the user id")
        void shouldDelegate() {
            // arrange
            Pageable pageable = PageRequest.of(0, 20);
            Page<TransactionDescriptionDto> page = new PageImpl<>(List.of(new TransactionDescriptionDto("Costco", 3L, null, null)));
            when(transactionDescriptionRepository.findDescriptions(USER_ID, "cos", true, pageable)).thenReturn(page);

            // act
            Page<TransactionDescriptionDto> result = transactionDescriptionService.getDescriptions(USER_ID, "cos", true, pageable);

            // assert & verify
            assertSame(page, result);
            verify(transactionDescriptionRepository).findDescriptions(USER_ID, "cos", true, pageable);
        }
    }

    /** {@code getDescriptionGroups} groups the repository's full description list, pages the groups and counts unlinked descriptions. */
    @Nested
    @DisplayName("getDescriptionGroups")
    class GetDescriptionGroupsTests {
        private final List<TransactionDescriptionDto> rows = List.of(
                new TransactionDescriptionDto("KROGER #431 ROSWELL GA", 105L, null, null),
                new TransactionDescriptionDto("KROGER #512", 100L, null, null),
                new TransactionDescriptionDto("PUBLIX #1201", 60L, 9L, "Publix"),
                new TransactionDescriptionDto("KROGER FUEL CTR #1431", 38L, null, null));

        @Test
        @DisplayName("should group, page and count unlinked descriptions")
        void shouldGroupAndPage() {
            // arrange
            when(transactionDescriptionRepository.findAllDescriptions(USER_ID, false)).thenReturn(rows);

            // act
            DescriptionGroupPageDto result = transactionDescriptionService.getDescriptionGroups(USER_ID, null, false, PageRequest.of(0, 2));

            // assert & verify
            assertEquals(List.of("kroger", "kroger fuel ctr"), result.content().stream().map(DescriptionGroupDto::key).toList());
            assertEquals(3L, result.page().totalElements());
            assertEquals(2L, result.page().totalPages());
            assertEquals(0L, result.page().number());
            assertEquals(3L, result.unlinkedDescriptionCount());
            verify(transactionDescriptionRepository).findAllDescriptions(USER_ID, false);
        }

        @Test
        @DisplayName("should return the last partial page and an empty page past the end")
        void shouldPageToTheEnd() {
            // arrange
            when(transactionDescriptionRepository.findAllDescriptions(USER_ID, true)).thenReturn(rows);

            // act
            DescriptionGroupPageDto last = transactionDescriptionService.getDescriptionGroups(USER_ID, null, true, PageRequest.of(1, 2));
            DescriptionGroupPageDto past = transactionDescriptionService.getDescriptionGroups(USER_ID, null, true, PageRequest.of(5, 2));

            // assert & verify
            assertEquals(List.of("publix"), last.content().stream().map(DescriptionGroupDto::key).toList());
            assertEquals(List.of(), past.content());
            assertEquals(3L, past.page().totalElements());
        }

        @Test
        @DisplayName("should apply the search to the groups but not to the unlinked count")
        void shouldSearchWithoutChangingCount() {
            // arrange
            when(transactionDescriptionRepository.findAllDescriptions(USER_ID, true)).thenReturn(rows);

            // act
            DescriptionGroupPageDto result = transactionDescriptionService.getDescriptionGroups(USER_ID, "kroger -fuel", true, PageRequest.of(0, 20));

            // assert & verify
            assertEquals(List.of("kroger"), result.content().stream().map(DescriptionGroupDto::key).toList());
            assertEquals(List.of("kroger fuel ctr"), result.content().get(0).similarKeys());
            assertEquals(3L, result.unlinkedDescriptionCount());
        }
    }
}
