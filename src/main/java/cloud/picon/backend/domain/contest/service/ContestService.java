package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.dto.CurrentContestResponse;
import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.repository.ContestRepository;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContestService {

    private final ContestRepository contestRepository;
    private final S3ImageUrlProvider imageUrlProvider;
    private final ContestPeriodPolicy period;

    public CurrentContestResponse getCurrent() {
        var today = period.dateAt(period.now());
        return contestRepository.findCurrentOpen(today)
                .or(contestRepository::findFirstByOrderByStartDateDescIdDesc)
                .map(contest -> toResponse(contest, today))
                .orElse(null);
    }

    private CurrentContestResponse toResponse(Contest contest, LocalDate today) {
        String key = contest.getThumbnailKey();
        String url = key == null || key.isBlank() ? null : imageUrlProvider.getImageUrl(key);
        return new CurrentContestResponse(contest.getId(), contest.getTitle(), contest.getDescription(),
                contest.getStartDate(), contest.getEndDate(), url, period.effectiveStatus(contest, today));
    }
}
