package controller.internal;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.CategoryData;
import model.dto.request.category.CategoryRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import service.internal.AdminCategoryService;


public class AdminCategoryRouter extends BaseRouter {
    private final AdminCategoryService adminCategoryService;

    public AdminCategoryRouter(AdminCategoryService adminCategoryService) {
        super("/internal/category");
        this.adminCategoryService = adminCategoryService;
    }

    /**
     * 관리자 카테고리 등록 API.
     *
     * @param dto 카테고리 생성 정보
     * @return 생성된 카테고리 ID
     */
    @Post()
    public IdResponse createCategory(CategoryRequest dto) {
        return adminCategoryService.createCategory(dto);
    }

    /**
     * 관리자 카테고리 단건 조회 API.
     *
     * @param categoryId 카테고리 ID
     * @return 카테고리 정보
     */
    @Get("/{category_id}")
    public SingleDataResponse<CategoryData> getCategory(@Path("category_id") long categoryId) {
        return adminCategoryService.getCategory(categoryId);
    }

    /**
     * 관리자 카테고리 전체 목록 조회 API.
     *
     * @param limit 최대 조회 개수
     * @return 카테고리 목록
     */
    @Get()
    public DataCollectionResponse<CategoryData> getAllCategory(@Query(value = "limit", required = false) Integer limit) {
        return adminCategoryService.getAllCategory(limit);
    }

    /**
     * 관리자 카테고리 수정 API.
     *
     * @param categoryId 카테고리 ID
     * @param dto 수정할 카테고리 정보
     * @return 수정된 카테고리 ID
     */
    @Patch("/{category_id}")
    public IdResponse updateCategory(@Path("category_id") long categoryId, CategoryRequest dto) {
        return adminCategoryService.editCategory(categoryId, dto);
    }

    /**
     * 관리자 카테고리 삭제 API.
     *
     * @param categoryId 카테고리 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{category_id}")
    public DeleteResponse deleteCategory(@Path("category_id") long categoryId) {
        return adminCategoryService.deleteCategory(categoryId);
    }

}
