package controller.external;

import auth.CurrentUser;
import com.minihttp.core.route.BaseRouter;
import com.minihttp.core.route.annotation.*;
import model.dto.request.like.LikeRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import service.external.ReviewLikeService;


public class ReviewLikeRouter extends BaseRouter {
    private final ReviewLikeService reviewLikeService;

    public ReviewLikeRouter(ReviewLikeService reviewLikeService) {
        this.reviewLikeService = reviewLikeService;
        super("/reivew/like");
    }

    /**
     * 리뷰 좋아요/싫어요 등록 API.
     *
     * @param dto 좋아요 타입 정보
     * @param reviewId 리뷰 ID
     * @param userId 유저 ID
     * @return 생성된 좋아요 ID
     */
    @Post("/{review_id}")
    public IdResponse createReviewLike(LikeRequest dto, @Path("review_id") Long reviewId, @Depends(CurrentUser.class) Long userId) {
        return reviewLikeService.createReviewLike(reviewId, userId, dto);
    }

    /**
     * 리뷰 좋아요/싫어요 수정 API.
     *
     * @param dto 변경할 좋아요 타입 정보
     * @param reviewId 리뷰 ID
     * @param userId 유저 ID
     * @return 수정된 좋아요 ID
     */
    @Patch("/{review_id}")
    public IdResponse updateReviewLike(LikeRequest dto, @Path("review_id") Long reviewId, @Depends(CurrentUser.class) Long userId) {
        return reviewLikeService.editReviewLike(reviewId, userId, dto);
    }
    /**
     * 리뷰 좋아요/싫어요 취소 API.
     *
     * @param reviewId 리뷰 ID
     * @param userId 유저 ID
     * @return 삭제 성공 여부
     */
    @Delete("/{review_id}")
    public DeleteResponse deleteReviewLike(@Path("review_id") Long reviewId, @Depends(CurrentUser.class) Long userId) {
        return reviewLikeService.deleteReviewLike(reviewId, userId);
    }


}
