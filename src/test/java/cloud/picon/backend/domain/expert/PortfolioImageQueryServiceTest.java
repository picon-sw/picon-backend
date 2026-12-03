package cloud.picon.backend.domain.expert;

import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.expert.repository.ExpertImageRepository;
import cloud.picon.backend.domain.expert.service.PortfolioImageQueryService;
import cloud.picon.backend.domain.photostyle.repository.PhotoStyleQueryRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PortfolioImageQueryServiceTest {

    private final ExpertImageRepository repository = mock(ExpertImageRepository.class);
    private final PhotoStyleQueryRepository styles = mock(PhotoStyleQueryRepository.class);
    private final PortfolioImageQueryService service = new PortfolioImageQueryService(repository, styles);

    @Test
    void oversizedOffsetCountsOnceAndDoesNotRunUnsupportedPageQuery() {
        when(styles.findPortfolioMatchingStyleId(12L)).thenReturn(Optional.of(11L));
        when(repository.countPortfolioImages("EDITING", 12L, 11L)).thenReturn(25L);

        var result = service.getPortfolioImages(Specialty.EDITING, 12L, Integer.MAX_VALUE, 100);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isEqualTo(25);
        assertThat(result.getPageable().getOffset()).isEqualTo(214748364700L);
        verify(styles).findPortfolioMatchingStyleId(12L);
        verify(repository).countPortfolioImages("EDITING", 12L, 11L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void offsetEqualToTotalIsAnEmptyPage() {
        long offset = (long) Integer.MAX_VALUE * 10;
        when(repository.countPortfolioImages(null, null, null)).thenReturn(offset);

        var result = service.getPortfolioImages(null, null, Integer.MAX_VALUE, 10);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isEqualTo(offset);
        verify(repository).countPortfolioImages(null, null, null);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void realDataBeyondJpaOffsetLimitFailsExplicitlyInsteadOfReturningFalseEmptyPage() {
        when(repository.countPortfolioImages(null, null, null)).thenReturn((long) Integer.MAX_VALUE * 10 + 1);

        assertThatThrownBy(() -> service.getPortfolioImages(null, null, Integer.MAX_VALUE, 10))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR))
                .hasMessageContaining("offset");
        verify(repository).countPortfolioImages(null, null, null);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void ordinaryPageUsesExistingPageQueryWithoutAnExtraCount() {
        PageRequest pageable = PageRequest.of(0, 10);
        when(repository.findPortfolioImages("SHOOTING", null, null, pageable)).thenReturn(Page.empty(pageable));

        assertThat(service.getPortfolioImages(Specialty.SHOOTING, null, 0, 10)).isEmpty();

        verify(repository).findPortfolioImages("SHOOTING", null, null, pageable);
        verifyNoInteractions(styles);
        verifyNoMoreInteractions(repository);
    }
}
