package service.external;

import exception.EmptyImageException;
import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.Review;
import model.domain.Reward;
import model.dto.ReviewData;
import model.dto.response.DataCollectionResponse;
import model.dto.response.ImageData;
import model.dto.response.SingleDataResponse;
import repository.ProjectRepository;
import repository.ReviewRepository;
import repository.RewardRepository;
import service.BaseService;

import java.util.List;


@RequiredArgsConstructor
public class ReviewQueryService extends BaseService {

    private final ReviewRepository reviewRepository;
    private final RewardRepository rewardRepository;
    private final ProjectRepository projectRepository;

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

            return SingleDataResponse.<ReviewData>builder()
                    .data(Serializer.toData(review, ReviewData.class))
                    .build();
        });
    }
    /**
     * 유저가 작성한 리뷰 목록 조회.
     *
     * @param userId 유저 ID
     * @return 리뷰 목록
     */
    public DataCollectionResponse<ReviewData> getUserReview(Long userId) {
        return tx.execute(true, () -> {
            List<ReviewData> dtoList = Serializer.toDataList(reviewRepository.findByUser(userId), ReviewData.class);
            return DataCollectionResponse.<ReviewData>builder()
                .datas(dtoList)
                .amount((long) dtoList.size())
                .build();
        });
    }
    /**
     * 리워드별 리뷰 목록 조회.
     *
     * @param rewardId 리워드 ID
     * @return 리뷰 목록
     * @throws NotFoundException 리워드가 없을 때
     */
    public DataCollectionResponse<ReviewData> getRewardReview(Long rewardId) {
        return tx.execute(true, () -> {
            if (!rewardRepository.isExistById(rewardId)) {
                throw new NotFoundException("Not Exist Reward");
            }

            List<ReviewData> dtoList = Serializer.toDataList(reviewRepository.findByReward(rewardId), ReviewData.class);

            return DataCollectionResponse.<ReviewData>builder()
                .datas(dtoList)
                .amount((long) dtoList.size())
                .build();
        });
    }

    /**
     * 프로젝트별 리뷰 목록 조회.
     *
     * @param projectId 프로젝트 ID
     * @return 리뷰 목록
     * @throws NotFoundException 프로젝트가 없을 때
     */
    public DataCollectionResponse<ReviewData> getProjectReview(Long projectId) {
        return tx.execute(true, () -> {
            if (!projectRepository.isExistById(projectId)) {
                throw new NotFoundException("Not Exist Project");
            }

            List<Reward> rewardList = rewardRepository.findByProjectId(projectId);
            List<ReviewData> dtoList = Serializer.toDataList(reviewRepository.findByRewards(rewardList), ReviewData.class);
            return DataCollectionResponse.<ReviewData>builder()
                .datas(dtoList)
                .amount((long) dtoList.size())
                .build();
        });
    }
    /**
     * 리뷰 첨부 이미지 조회.
     *
     * @param reviewId 리뷰 ID
     * @return 이미지 데이터
     * @throws NotFoundException 리뷰가 없을 때
     * @throws EmptyImageException 이미지가 없을 때
     */
    public ImageData getReviewImage(Long reviewId) {
        return tx.execute(true, () -> {
            Review review = reviewRepository.findById(reviewId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Review"));

            if (review.getImgFile() == null || review.getImgFile().length == 0) {
                throw new EmptyImageException();
            }
            return new ImageData(review.getImgFile());
        });
    }
}
