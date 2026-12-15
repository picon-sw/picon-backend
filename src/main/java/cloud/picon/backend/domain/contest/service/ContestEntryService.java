package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.code.ContestErrorCode;
import cloud.picon.backend.domain.contest.dto.ContestEntryPageResponse;
import cloud.picon.backend.domain.contest.dto.ContestEntrySort;
import cloud.picon.backend.domain.contest.entity.ContestCategory;
import cloud.picon.backend.domain.contest.repository.ContestEntryQueryRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContestEntryService {
    private final ContestEntryQueryRepository repository;
    private final S3ImageUrlProvider imageUrlProvider;

    @Transactional(readOnly = true)
    public ContestEntryPageResponse find(long contestId, ContestCategory category, ContestEntrySort sort,
                                         int page, int size, long memberId) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var totals = repository.totals(contestId, category)
                .orElseThrow(() -> new BusinessException(ContestErrorCode.CONTEST_NOT_FOUND));
        var items = repository.find(contestId, category, sort, page, size, memberId).stream()
                .map(row -> new ContestEntryPageResponse.Item(row.entryId(), row.title(),
                        imageUrlProvider.getImageUrl(row.imageKey()), row.authorName(),
                        row.voteCount(), row.voted(), row.isMine()))
                .toList();
        var pagination = PageResponse.of(items, page, size, totals.totalElements());
        return new ContestEntryPageResponse(items, page, size, totals.totalElements(), pagination.totalPages(),
                pagination.last(), totals.totalVoteCount());
    }
}
