package service.internal;

import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.Review;
import model.dto.ReviewData;
import model.dto.response.DataCollectionResponse;
import model.dto.response.SingleDataResponse;
import repository.ReviewRepository;
import service.BaseService;

import java.util.List;


@RequiredArgsConstructor
public class AdminReviewQueryService extends BaseService {
    private final ReviewRepository reviewRepository;

    /**
     * 리뷰 단건 조회.
     *
     * @param reviewId 리뷰 ID
     * @return 리뷰 상세 정보
     * @throws NotFoundException 리뷰가 없을 때
     */
    public SingleDataResponse<ReviewData> getReview(Long reviewId) {
        return tx.execute(true, () -> {
            Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("Not Exist Review"));

            return new SingleDataResponse<>(
                Serializer.toData(review, ReviewData.class)
            );
        });
    }

    /**
     * 전체 리뷰 목록 조회.
     *
     * @param limit 최대 조회 개수
     * @return 리뷰 목록
     */
    public DataCollectionResponse<ReviewData> getAllReviews(Integer limit) {
        return tx.execute(true, () -> {
            List<Review> reviewList = reviewRepository.findAll(limit);

            return DataCollectionResponse.<ReviewData>builder()
                    .datas(Serializer.toDataList(reviewList, ReviewData.class))
                    .amount((long) reviewList.size())
                    .build();
        });
    }
}
