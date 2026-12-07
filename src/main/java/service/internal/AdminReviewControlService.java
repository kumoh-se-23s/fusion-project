package service.internal;

import exception.NotFoundException;
import exception.OutOfRangeException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.*;
import model.dto.request.review.AdminReviewRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import repository.*;
import service.BaseService;
import util.ImageCompressor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 관리자가 리뷰를 관리하는 서비스 클래스
 * @since 2026-11-09
 * @author 김민규
 * @version 1.0
**/
@RequiredArgsConstructor
public class AdminReviewControlService extends BaseService {
    private static final BigDecimal MIN_RATING = new BigDecimal("0.0");
    private static final BigDecimal MAX_RATING = new BigDecimal("5.0");

    private final ReviewLikeRepository reviewLikeRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final RewardRepository rewardRepository;

    public IdResponse createReview(AdminReviewRequest dto) {
        return tx.execute(false, () -> {
            AppUser user = userRepository.findById(dto.getUserId())
                    .orElseThrow(() -> new NotFoundException("Not Exist User"));

            Reward reward = rewardRepository.findById(dto.getRewardId())
                    .orElseThrow(() -> new NotFoundException("Not Exist Reward"));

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

    public IdResponse editReview(Long reviewId, AdminReviewRequest dto) {
        return tx.execute(false, () -> {
            Map<String, Object> dtoMap = dto.getRequest().toUpdateMap();

            if (dto.getRewardId() != null) {
                if (dto.getRequest().getImgFile() != null && dto.getRequest().getImgFile().length != 0) {
                    dto.getRequest().setImgFile(ImageCompressor.compressImage(dto.getRequest().getImgFile()));
                }
                Reward reward = rewardRepository.findById(dto.getRewardId())
                        .orElseThrow(() -> new NotFoundException("Not Exist Reward"));


                dtoMap.put("reward", reward);
            }

            BigDecimal rating = dto.getRequest().getRating();
            if (rating != null && (rating.compareTo(MIN_RATING) < 0 || rating.compareTo(MAX_RATING) > 0)) {
                throw new OutOfRangeException("Rating must be between " + MIN_RATING + " and " + MAX_RATING);
            }
            Review review = reviewRepository.update(reviewId, dtoMap)
                    .orElseThrow(() -> new NotFoundException("Not Exist Review"));

            return new IdResponse(review.getId());
        });
    }

    public DeleteResponse deleteReview(Long reviewId) {
        return tx.execute(false, () ->{
            if (!reviewRepository.isExistById(reviewId)) {
                throw new NotFoundException("Not Exist Review");
            }

            return new DeleteResponse(
                    reviewRepository.delete(reviewId)
            );
        });
    }

    public DeleteResponse deleteReviewAllLikes(Long reviewId) {
        return tx.execute(() -> {
            boolean result = true;
            Review review = reviewRepository.findById(reviewId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Review"));

            List<ReviewLike> reviewLikeList = reviewLikeRepository.findByReview(reviewId);

            Long reviewLikeCount = review.getLikeCount();
            Long reviewDislikeCount = review.getDislikeCount();

            for (ReviewLike reviewLike : reviewLikeList) {
                Boolean reviewType = reviewLike.getLikeType();

                if (!reviewLikeRepository.delete(reviewLike.getId())) {
                    result = false;
                } else {
                    if (reviewType) {
                        reviewLikeCount -= 1;
                    } else {
                        reviewDislikeCount -= 1;
                    }
                }
            }

            reviewRepository.updateByLike(review.getId(), reviewLikeCount);
            reviewRepository.updateByDislike(review.getId(), reviewDislikeCount);

            return new DeleteResponse(result);
        });
    }
}
