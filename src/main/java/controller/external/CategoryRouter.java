package controller.external;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.CategoryData;
import model.dto.response.DataCollectionResponse;
import service.external.CategoryService;


public class CategoryRouter extends BaseRouter {
    private final CategoryService categoryService;

    public CategoryRouter(CategoryService categoryService) {
        super("/category");
        this.categoryService = categoryService;
    }

    /**
     * 전체 카테고리 목록 조회 API.
     *
     * @param limit 최대 조회 개수
     * @param searchType 정렬 기준
     * @return 카테고리 목록
     */
    @Get()
    public DataCollectionResponse<CategoryData> getAllCategory(
            @Query(value = "limit", required = false) Integer limit,
            @Query(value = "search_type", required = false) String searchType) {
        return categoryService.getAllCategory(limit, searchType);
    }
}
