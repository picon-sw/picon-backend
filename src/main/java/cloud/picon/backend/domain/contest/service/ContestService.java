package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.dto.CurrentContestResponse;
import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import cloud.picon.backend.domain.contest.repository.ContestRepository;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContestService {

    private final ContestRepository contestRepository;
    private final S3ImageUrlProvider imageUrlProvider;

    public CurrentContestResponse getCurrent() {
        return contestRepository.findFirstByStatusOrderByStartDateDescIdDesc(ContestStatus.OPEN)
                .or(contestRepository::findFirstByOrderByStartDateDescIdDesc)
                .map(this::toResponse)
                .orElse(null);
    }

    private CurrentContestResponse toResponse(Contest contest) {
        String key = contest.getThumbnailKey();
        String url = key == null || key.isBlank() ? null : imageUrlProvider.getImageUrl(key);
        return new CurrentContestResponse(contest.getId(), contest.getTitle(), contest.getDescription(),
                contest.getStartDate(), contest.getEndDate(), url, contest.getStatus());
    }
}
