package service.external;

import exception.AlreadyExistException;
import exception.NotFoundException;
import exception.NotNullException;
import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.Review;
import model.domain.ReviewLike;
import model.dto.request.like.LikeRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import repository.ReviewLikeRepository;
import repository.ReviewRepository;
import repository.UserRepository;
import service.BaseService;

import java.util.Objects;
import java.util.Optional;


@RequiredArgsConstructor
public class ReviewLikeService extends BaseService {
    private final ReviewLikeRepository reviewLikeRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;

    /**
     * 리뷰 좋아요/싫어요 등록.
     *
     * @param ReviewId 리뷰 ID
     * @param userId 유저 ID
     * @param request 좋아요 타입 정보
     * @return 생성된 좋아요 ID
     * @throws NotFoundException 리뷰나 유저가 없을 때
     * @throws NotNullException likeType이 null일 때
     */
    public IdResponse createReviewLike(Long ReviewId, Long userId, LikeRequest request) {
        return tx.execute(() -> {
            Review review = reviewRepository.findById(ReviewId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Review"));


            AppUser user = userRepository.findById(userId)
                    .orElseThrow(() -> new NotFoundException("Not Exist User"));


            updateLikeValue(review, request.getLikeType(), 1);

            return new IdResponse(
                    reviewLikeRepository.create(
                        ReviewLike.builder()
                            .likeType(request.getLikeType())
                            .review(review)
                            .user(user)
                            .build()
                    ).getId()

            );

        });
    }

    /**
     * 리뷰 좋아요/싫어요 수정.
     *
     * @param ReviewId 리뷰 ID
     * @param userId 유저 ID
     * @param request 변경할 좋아요 타입 정보
     * @return 수정된 좋아요 ID
     * @throws NotFoundException 좋아요 이력이나 리뷰가 없을 때
     * @throws AlreadyExistException 기존과 같은 타입일 때
     */
    public IdResponse editReviewLike(Long ReviewId, Long userId, LikeRequest request) {
        return tx.execute(() -> {
            ReviewLike reviewLike = reviewLikeRepository.findByReviewAndUser(ReviewId, userId).stream()
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Not Exist ReviewLike"));

            if (reviewLike.getLikeType() == request.getLikeType()) {
                throw new AlreadyExistException("Same Like Type");
            }
            Review review = updateLikeValue(reviewLike.getReview(), reviewLike.getLikeType(), -1);
            review = updateLikeValue(review, request.getLikeType(), 1);

            return new IdResponse(
                    reviewLikeRepository.update(reviewLike.getId(), request.toUpdateMap())
                            .orElseThrow(() -> new NotFoundException("Not Exist ReviewLike"))
                            .getId()
            );
        });
    }
    /**
     * 리뷰 좋아요/싫어요 취소.
     *
     * @param ReviewId 리뷰 ID
     * @param userId 유저 ID
     * @return 삭제 성공 여부
     * @throws NotFoundException 좋아요 이력이 없을 때
     */
    public DeleteResponse deleteReviewLike(Long ReviewId, Long userId) {
        return tx.execute(() -> {
            ReviewLike reviewLike = reviewLikeRepository.findByReviewAndUser(ReviewId, userId).stream()
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Not Exist ReviewLike"));

            updateLikeValue(reviewLike.getReview(), reviewLike.getLikeType(), -1);
            return new DeleteResponse(reviewLikeRepository.delete(reviewLike.getId()));
        });
    }

    /**
     * 리뷰 좋아요/싫어요 카운트 증감.
     */
    private Review updateLikeValue(Review review, Boolean likeType, int change) {
        if (Objects.isNull(likeType)) {
            throw new NotNullException("LikeType is Null");
        }

        Long current = likeType ? review.getLikeCount() : review.getDislikeCount();
        current += change;

        Optional<Review> result;
        if (likeType) {
            result = reviewRepository.updateByLike(review.getId(), Math.max(current, 0L));
        } else {
            result = reviewRepository.updateByDislike(review.getId(), Math.max(current, 0L));
        }

        return result.orElseThrow(() -> new NotFoundException("Not Exist Review"));
    }
}
