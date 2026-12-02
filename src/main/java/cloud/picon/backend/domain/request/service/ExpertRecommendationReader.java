package cloud.picon.backend.domain.request.service;

import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.domain.region.repository.RegionQueryRepository;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.repository.ExpertRecommendationRepository;
import cloud.picon.backend.domain.request.repository.ExpertRecommendationRepository.CandidateRow;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

// 추천 대상과 포트폴리오 키를 한 읽기 트랜잭션에서 조회. 이미지 URL 서명은 트랜잭션 밖(서비스)에서 함
@Component
@RequiredArgsConstructor
public class ExpertRecommendationReader {

    private final ExpertRecommendationRepository repository;
    private final RegionQueryRepository regions;

    public record Result(List<CandidateRow> experts, Map<Long, List<String>> portfolioImageKeys) {
    }

    @Transactional(readOnly = true)
    public Result shooting(long memberId, long photoStyleId, long regionCode) {
        var style = repository.findStyleLineage(photoStyleId).orElseThrow(ExpertRecommendationReader::invalid);
        if (!regions.isSelectable(regionCode)) {
            throw invalid();
        }
        var region = repository.findRegionDepths(regionCode).orElseThrow(ExpertRecommendationReader::invalid);
        return withImages(repository.findShooting(memberId, style, region), RequestServiceType.SHOOTING);
    }

    @Transactional(readOnly = true)
    public Result editing(long memberId, List<EditItem> editItems) {
        return withImages(repository.findEditing(memberId, editItems), RequestServiceType.EDITING);
    }

    private Result withImages(List<CandidateRow> experts, RequestServiceType serviceType) {
        var ids = experts.stream().map(CandidateRow::expertId).toList();
        return new Result(experts, repository.findPortfolioImageKeys(ids, serviceType.specialty()));
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_REQUEST);
    }
}
