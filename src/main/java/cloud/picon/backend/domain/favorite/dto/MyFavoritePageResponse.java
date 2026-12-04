package cloud.picon.backend.domain.favorite.dto;

import cloud.picon.backend.global.apipayload.PageResponse;

import java.util.List;

public record MyFavoritePageResponse(
        List<MyFavoriteResponse> content, int page, int size, long totalElements, long totalPages, boolean last,
        TabCounts tabCounts
) {
    public record TabCounts(long all, long shooting, long editing) {
    }

    public static MyFavoritePageResponse from(PageResponse<MyFavoriteResponse> page, TabCounts tabCounts) {
        return new MyFavoritePageResponse(page.content(), page.page(), page.size(), page.totalElements(),
                page.totalPages(), page.last(), tabCounts);
    }
}
