package cloud.picon.backend.domain.request.service;

import cloud.picon.backend.domain.request.dto.MyRequestPageResponse;
import cloud.picon.backend.domain.request.repository.MyRequestRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MyRequestService {
    private final MyRequestRepository repository;

    public MyRequestPageResponse find(long memberId, String status, int page, int size) {
        if (page < 0 || size < 1 || size > 100
                || (status != null && !"IN_PROGRESS".equals(status) && !"COMPLETED".equals(status))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var result = repository.find(memberId, status, page, size);
        long total = switch (status == null ? "" : status) {
            case "IN_PROGRESS" -> result.inProgressCount();
            case "COMPLETED" -> result.completedCount();
            default -> result.inProgressCount() + result.completedCount();
        };
        var pagination = PageResponse.of(result.content(), page, size, total);
        return new MyRequestPageResponse(pagination.content(), page, size, total, pagination.totalPages(),
                pagination.last(), result.inProgressCount(), result.completedCount());
    }
}
