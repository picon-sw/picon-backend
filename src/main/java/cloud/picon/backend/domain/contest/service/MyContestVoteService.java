package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.dto.MyContestVoteResponse;
import cloud.picon.backend.domain.contest.repository.MyContestVoteQueryRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MyContestVoteService {
    private final MyContestVoteQueryRepository repository;
    private final ContestPeriodPolicy period;
    private final S3ImageUrlProvider images;

    @Transactional(readOnly = true)
    public PageResponse<MyContestVoteResponse> find(long memberId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        long total = repository.countForMember(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if ((long) page * size >= total) {
            return PageResponse.of(List.of(), page, size, total);
        }

        var today = period.dateAt(period.now());
        var items = repository.find(memberId, page, size).stream()
                .map(row -> new MyContestVoteResponse(row.entryId(), row.title(), images.getImageUrl(row.imageKey()),
                        row.authorName(), row.category(), row.voteCount(), row.votedAt().atOffset(ZoneOffset.UTC),
                        row.contestId(), row.contestTitle(),
                        period.effectiveStatus(row.status(), row.startDate(), row.endDate(), today),
                        row.startDate(), row.endDate()))
                .toList();
        return PageResponse.of(items, page, size, total);
    }
}
