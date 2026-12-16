package service.external;

import constant.ProjectState;
import exception.*;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.*;
import model.dto.request.review.CreateReviewRequest;
import model.dto.request.review.ReviewDataRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import repository.*;
import service.BaseService;
import util.ImageCompressor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;


@RequiredArgsConstructor
public class ReviewCommandService extends BaseService {
    private static final BigDecimal MIN_RATING = new BigDecimal("0.0");
    private static final BigDecimal MAX_RATING = new BigDecimal("5.0");

    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final DonateRepository donateRepository;
    private final RewardRepository rewardRepository;

    /**
     * 리워드 리뷰 작성.
     *
     * @param dto 리뷰 생성 정보
     * @param userId 작성자 ID
     * @return 생성된 리뷰 ID
     * @throws NotFoundException 유저나 리워드가 없을 때
     * @throws NotCompleteProjectException 프로젝트 미완료 또는 배송 전일 때
     * @throws AlreadyExistException 이미 리뷰를 작성했을 때
     * @throws OutOfRangeException 평점이 0.0~5.0 범위를 벗어났을 때
     */
    public IdResponse createReview(CreateReviewRequest dto, Long userId) {
        return tx.execute(false, () -> {
            AppUser user = userRepository.findById(userId)
                    .orElseThrow(() -> new NotFoundException("Not Exist User"));

            Reward reward= rewardRepository.findById(dto.getRewardId())
                    .orElseThrow(() -> new NotFoundException("Not Exist Reward"));


            List<Donate> donateList = donateRepository.findByUserAndReward(user, reward);

            boolean isDelivered = false;
            for (Donate donate : donateList) {
                if (donate.getState()) {
                    isDelivered = true;
                    break;
                }
            }

            if (reward.getProject().getState() != ProjectState.COMPLETED || !isDelivered) {
                throw new NotCompleteProjectException("Not Allowed Write Review");
            }

            if (reviewRepository.isExistUserAndReward(user, reward)) {
                throw new AlreadyExistException();
            }

            if (dto.getRequest().getImgFile() != null && dto.getRequest().getImgFile().length != 0) {
                dto.getRequest().setImgFile(ImageCompressor.compressImage(dto.getRequest().getImgFile()));
            }

            Review review = Serializer.toDomain(dto.getRequest(), Review.class)
                    .toBuilder()
                    .reward(reward)
                    .user(user)
                    .build();
            
            BigDecimal rating = review.getRating();
            if (rating != null && (rating.compareTo(MIN_RATING) < 0 || rating.compareTo(MAX_RATING) > 0)) {
                throw new OutOfRangeException("Rating must be between " + MIN_RATING + " and " + MAX_RATING);
            }

            return new IdResponse(reviewRepository.create(review).getId());
        });
    }

    /**
     * 본인 리뷰 수정.
     *
     * @param userId 유저 ID
     * @param reviewId 리뷰 ID
     * @param request 수정할 리뷰 정보
     * @return 수정된 리뷰 ID
     * @throws NotFoundException 리뷰가 없을 때
     * @throws InvalidUserException 작성자가 아닐 때
     * @throws OutOfRangeException 평점이 0.0~5.0 범위를 벗어났을 때
     */
    public IdResponse editReview(Long userId, Long reviewId, ReviewDataRequest request) {
        return tx.execute(false, () -> {
            Review review = reviewRepository.findById(reviewId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Review"));

            if (!Objects.equals(review.getUser().getId(), userId)) {
                throw new InvalidUserException();
            }

            if (request.getRating() != null) {
                if (request.getRating().compareTo(MIN_RATING) < 0 || request.getRating().compareTo(MAX_RATING) > 0) {
                    throw new OutOfRangeException("Rating must be between " + MIN_RATING + " and " + MAX_RATING);
                }
            }
            if (request.getImgFile() != null && request.getImgFile().length != 0) {
                request.setImgFile(ImageCompressor.compressImage(request.getImgFile()));
            }

            Map<String, Object> dtoMap = request.toUpdateMap();

            return new IdResponse(
                    reviewRepository.update(reviewId, dtoMap)
                            .orElseThrow(() -> new NotFoundException("Not Exist Review"))
                            .getId()
            );
        });
    }

    /**
     * 본인 리뷰 삭제.
     *
     * @param userId 유저 ID
     * @param reviewId 리뷰 ID
     * @return 삭제 성공 여부
     * @throws NotFoundException 리뷰가 없을 때
     * @throws InvalidUserException 작성자가 아닐 때
     */
    public DeleteResponse deleteReview(Long userId, Long reviewId) {
        return tx.execute(false, () -> {
            Review review = reviewRepository.findById(reviewId)
                        .orElseThrow(() -> new NotFoundException("Not Exist Review"));

            if (!Objects.equals(review.getUser().getId(), userId)) {
                throw new InvalidUserException();
            }

            return new DeleteResponse(reviewRepository.delete(reviewId));
        });
    }

}
