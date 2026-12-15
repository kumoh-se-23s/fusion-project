package controller.internal;

import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.ReviewData;
import model.dto.request.review.AdminReviewRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import service.internal.AdminReviewControlService;
import service.internal.AdminReviewQueryService;


public class AdminReviewRouter extends BaseRouter {
    private final AdminReviewControlService adminReviewControlService;
    private final AdminReviewQueryService adminReviewQueryService;

    public AdminReviewRouter(
            AdminReviewControlService adminReviewControlService,
            AdminReviewQueryService adminReviewQueryService) {
        this.adminReviewControlService = adminReviewControlService;
        this.adminReviewQueryService = adminReviewQueryService;
        super("/internal/review");
    }
    /**
     * 관리자 리뷰 등록 API.
     *
     * @param dto 리뷰 생성 정보
     * @return 생성된 리뷰 ID
     */
    @Post()
    public IdResponse createReview(AdminReviewRequest dto) {
        return adminReviewControlService.createReview(dto);
    }

    /**
     * 관리자 리뷰 단건 조회 API.
     *
     * @param reviewId 리뷰 ID
     * @return 리뷰 상세 정보
     */
    @Get("/{review_id}")
    public SingleDataResponse<ReviewData> getReview(@Path("review_id") long reviewId) {
        return adminReviewQueryService.getReview(reviewId);

    }

    /**
     * 관리자 리뷰 전체 목록 조회 API.
     *
     * @param limit 최대 조회 개수
     * @return 리뷰 목록
     */
    @Get()
    public DataCollectionResponse<ReviewData> getAllReview(@Query(value = "limit", required = false) Integer limit) {
        return adminReviewQueryService.getAllReviews(limit);
    }

    /**
     * 관리자 리뷰 수정 API.
     *
     * @param reviewId 리뷰 ID
     * @param dto 수정할 리뷰 정보
     * @return 수정된 리뷰 ID
     */
    @Patch("/{review_id}")
    public IdResponse updateReview(@Path("review_id") long reviewId, AdminReviewRequest dto) {
        return adminReviewControlService.editReview(reviewId, dto);
    }

    /**
     * 관리자 리뷰 삭제 API.
     *
     * @param reviewId 리뷰 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{review_id}")
    public DeleteResponse deleteReview(@Path("review_id") long reviewId) {
        return adminReviewControlService.deleteReview(reviewId);
    }
    /**
     * 리뷰 좋아요/싫어요 일괄 삭제 API.
     *
     * @param reviewId 리뷰 ID
     * @return 삭제 성공 여부
     */
    @Delete("/like/{review_id}")
    public DeleteResponse deleteProjectLikes(@Path("review_id") long reviewId) {
        return adminReviewControlService.deleteReviewAllLikes(reviewId);
    }
}
