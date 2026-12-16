package controller.external;

import auth.CurrentUser;
import com.minihttp.core.response.ImageResponse;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import com.minihttp.packet.HttpResponse;
import com.minihttp.packet.protocol.HttpStatus;
import model.dto.ReviewData;
import model.dto.request.review.CreateReviewRequest;
import model.dto.request.review.ReviewDataRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import service.external.ReviewCommandService;
import service.external.ReviewQueryService;


public class ReviewRouter extends BaseRouter {
    private final ReviewCommandService reviewCommandService;
    private final ReviewQueryService reviewQueryService;

    public ReviewRouter(
            ReviewCommandService reviewCommandService,
            ReviewQueryService reviewQueryService) {
        this.reviewCommandService = reviewCommandService;
        this.reviewQueryService = reviewQueryService;
        super("/review");
    }
    /**
     * 리뷰 등록 API.
     *
     * @param dto 리뷰 생성 정보
     * @param userId 유저 ID
     * @return 생성된 리뷰 ID
     */
    @Post()
    public IdResponse createReview(CreateReviewRequest dto, @Depends(CurrentUser.class) Long userId) {
        return reviewCommandService.createReview(dto, userId);
    }

    /**
     * 리뷰 단건 조회 API.
     *
     * @param reviewId 리뷰 ID
     * @return 리뷰 상세 정보
     */
    @Get("/{review_id}")
    public SingleDataResponse<ReviewData> getReview(@Path("review_id") long reviewId) {
        return reviewQueryService.getReview(reviewId);
    }

    /**
     * 내가 작성한 리뷰 목록 조회 API.
     *
     * @param userId 유저 ID
     * @return 리뷰 목록
     */
    @Get("/my")
    public DataCollectionResponse<ReviewData> getMyReview(@Depends(CurrentUser.class) Long userId) {
        return reviewQueryService.getUserReview(userId);
    }
    /**
     * 리워드별 리뷰 목록 조회 API.
     *
     * @param rewardId 리워드 ID
     * @return 리뷰 목록
     */
    @Get("/reward/{reward_id}")
    public DataCollectionResponse<ReviewData> getRewardReview(@Path("reward_id") Long rewardId) {
        return reviewQueryService.getRewardReview(rewardId);
    }

    /**
     * 프로젝트별 리뷰 목록 조회 API.
     *
     * @param projectId 프로젝트 ID
     * @return 리뷰 목록
     */
    @Get("/project/{project_id}")
    public DataCollectionResponse<ReviewData> getProjectReview(@Path("project_id") Long projectId) {
        return reviewQueryService.getProjectReview(projectId);
    }
    /**
     * 리뷰 첨부 이미지 조회 API.
     *
     * @param reviewId 리뷰 ID
     * @return WebP 이미지 응답
     */
    @Get("/image/{review_id}")
    public HttpResponse getImage(@Path("review_id") Long reviewId) {
        return ImageResponse.WebpResponse(HttpStatus.OK, reviewQueryService.getReviewImage(reviewId).getImageBytes());
    }
    /**
     * 리뷰 수정 API.
     *
     * @param reviewId 리뷰 ID
     * @param userId 유저 ID
     * @param dto 수정할 리뷰 정보
     * @return 수정된 리뷰 ID
     */
    @Patch("/{review_id}")
    public IdResponse updateReview(
            @Path("review_id") Long reviewId,
            @Depends(CurrentUser.class) Long userId,
            ReviewDataRequest dto) {
        return reviewCommandService.editReview(userId, reviewId, dto);
    }

    /**
     * 리뷰 삭제 API.
     *
     * @param userId 유저 ID
     * @param reviewId 리뷰 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{review_id}")
    public DeleteResponse deleteReview(@Depends(CurrentUser.class) Long userId, @Path("review_id") Long reviewId) {
        return reviewCommandService.deleteReview(userId, reviewId);
    }
}
