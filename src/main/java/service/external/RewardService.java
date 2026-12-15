
package service.external;

import constant.ProjectState;
import exception.*;
import lombok.RequiredArgsConstructor;

import model.Serializer;
import model.domain.Donate;
import model.domain.Project;
import model.domain.Reward;
import model.dto.RewardData;
import model.dto.request.reward.CreateRewardDataRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.ImageData;
import model.dto.response.SingleDataResponse;
import model.dto.response.IdResponse;

import repository.CategoryRepository;
import repository.DonateRepository;
import repository.ProjectRepository;
import repository.RewardRepository;
import service.BaseService;
import util.ImageCompressor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@RequiredArgsConstructor
public class RewardService extends BaseService {

    private final ProjectRepository projectRepository;
    private final DonateRepository donateRepository;
    private final RewardRepository rewardRepository;
    private final CategoryRepository categoryRepository;

    /**
     * 리워드 생성 <br>
     * 메이커 본인만 가능, 생성 후 목표금액 재계산
     * @param loginUserId 로그인한 유저 id
     * @param request 리워드 생성 정보
     * @return 리워드 id
     */
    public IdResponse createReward(
            Long loginUserId,
            CreateRewardDataRequest request) {

        return tx.execute(() -> createRewardInTransaction(loginUserId, request));
    }

    /** 트랜잭션 안에서 리워드 생성 */
    private IdResponse createRewardInTransaction(Long loginUserId, CreateRewardDataRequest request) {

        if (loginUserId == null || request == null) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        if (request.getRewardImg() != null && request.getRewardImg().length != 0) {
            request.setRewardImg(ImageCompressor.compressImage(request.getRewardImg()));
        }

        if (request.getProjectFk() == null) {
            throw new LimitNumberOutException(
                    "프로젝트 ID가 없습니다.");
        }

        if (request.getRewardName() == null
                || request.getRewardName().isBlank()) {
            throw new LimitNumberOutException(
                    "리워드 이름을 입력해야 합니다.");
        }

        if (request.getProvideDate() == null) {
            throw new LimitNumberOutException(
                    "리워드 제공 예정일이 없습니다.");
        }

        if (request.getProvideDate().toLocalDate().isBefore(LocalDate.now())) {
            throw new LimitNumberOutException(
                    "리워드 제공 예정일은 오늘보다 빠를 수 없습니다.");
        }

        if (request.getRewardPerAmount() == null
                || request.getRewardPerAmount()
                .compareTo(BigDecimal.ZERO) <= 0) {
            throw new LimitNumberOutException(
                    "리워드 금액은 0원보다 커야 합니다.");
        }

        if (request.getRewardMaxQuantity() == null
                || request.getRewardMaxQuantity() <= 0) {
            throw new LimitNumberOutException(
                    "리워드 수량은 1개 이상이어야 합니다.");
        }

        Project project = findProjectForUpdate(request.getProjectFk());

        if (project.getMaker() == null
                || !loginUserId.equals(
                project.getMaker().getId())) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        validateProvideDate(project, request.getProvideDate());
        request.prepareForCreate(project);

        Reward reward = Serializer.toDomain(
                request, Reward.class);

        Reward result = rewardRepository.create(reward);

        if (result == null) {
            throw new TransactionException(
                    "리워드 저장에 실패했습니다.");
        }

        boolean submitForApproval = project.getState() == ProjectState.JUST_USER_INPUT;
        recalculatePurposeAmount(project.getId(), submitForApproval);
        return new IdResponse(result.getId());
    }

    /**
     * 리워드 ID로 조회
     * @param rewardId 리워드 id
     * @return 리워드 정보
     */
    public SingleDataResponse<RewardData> getRewardById(
            Long rewardId) {
        return tx.execute(true, () -> {
            if (rewardId == null) {
                throw new LimitNumberOutException(
                        "리워드 ID가 없습니다.");
            }

            Reward reward = rewardRepository
                    .findById(rewardId)
                    .orElseThrow(() -> new NotFoundException(
                            "리워드를 찾을 수 없습니다."));

            RewardData dto = Serializer.toData(
                    reward, RewardData.class);

            return new SingleDataResponse<>(dto);
        });
    }

    /**
     * 프로젝트별 리워드 조회
     * @param projectId 프로젝트 id
     * @return 리워드 목록
     */
    public DataCollectionResponse<RewardData> findRewardByProject(
            Long projectId) {
        return tx.execute(true, () -> {
            if (projectId == null) {
                throw new LimitNumberOutException(
                        "프로젝트 ID가 없습니다.");
            }

            List<Reward> rewards =
                    rewardRepository.findByProjectId(projectId);

            return toCollection(rewards);
        });
    }

    /**
     * 본인이 후원한 리워드 조회
     * @param loginUserId 로그인한 유저 id
     * @param userId 조회할 유저 id
     * @return 후원한 리워드 목록
     */
    public DataCollectionResponse<RewardData> getRewardByDonate(
            Long loginUserId,
            Long userId) {
        return tx.execute(true, () -> {
            if (loginUserId == null
                    || !loginUserId.equals(userId)) {
                throw new InvalidRequestException("필수값이 누락됐습니다.");
            }

            List<Donate> donates =
                    donateRepository.findByUserId(userId);

            List<Reward> rewards = new ArrayList<>();

            for (Donate donate : donates) {
                if (donate.getReward() != null) {
                    rewards.add(donate.getReward());
                }
            }

            return toCollection(rewards);
        });
    }

    /**
     * 메이커별 리워드 조회
     * @param makerId 메이커 id
     * @return 메이커의 전체 프로젝트 리워드 목록
     */
    public DataCollectionResponse<RewardData> getRewardFindByMaker(
            Long makerId) {
        return tx.execute(true, () -> {
            if (makerId == null) {
                throw new LimitNumberOutException(
                        "메이커 ID가 없습니다.");
            }

            List<Project> projects =
                    projectRepository.findByUserId(makerId);

            List<Reward> rewards = new ArrayList<>();

            for (Project project : projects) {
                List<Reward> projectRewards =
                        rewardRepository.findByProjectId(
                                project.getId());

                if (projectRewards != null) {
                    rewards.addAll(projectRewards);
                }
            }

            return toCollection(rewards);
        });
    }

    /**
     * 리워드 수정 <br>
     * 메이커 본인만 가능, null인 값은 수정 안 함
     * @param loginUserId 로그인한 유저 id
     * @param rewardId 리워드 id
     * @param request 수정할 값
     */
    public void updateReward(
            Long loginUserId,
            Long rewardId,
            CreateRewardDataRequest request) {
        if (loginUserId == null
                || rewardId == null
                || request == null) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        changeReward(rewardId, reward -> updateRewardInTransaction(loginUserId, reward, request));
    }

    /** 트랜잭션 안에서 리워드 수정, 금액이나 수량 바뀌면 목표금액 재계산 */
    private void updateRewardInTransaction(Long loginUserId, Reward reward, CreateRewardDataRequest request) {
        Project project = reward.getProject();

        if (project == null
                || project.getMaker() == null
                || !loginUserId.equals(
                project.getMaker().getId())) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        if (request.getProjectFk() != null
                && !request.getProjectFk().equals(
                project.getId())) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        Map<String, Object> updates = new HashMap<>();

        if (request.getRewardName() != null) {
            if (request.getRewardName().isBlank()) {
                throw new LimitNumberOutException(
                        "리워드 이름이 비어 있습니다.");
            }

            updates.put("name",
                    request.getRewardName());
        }

        if (request.getRewardImg() != null && request.getRewardImg().length != 0) {
            updates.put("imgFile",
                    ImageCompressor.compressImage(request.getRewardImg()));
        }

        if (request.getRewardText() != null) {
            updates.put("text",
                    request.getRewardText());
        }

        if (request.getProvideDate() != null) {
            validateProvideDate(project, request.getProvideDate());
            updates.put("provideDate",
                    request.getProvideDate());
        }

        if (request.getRewardPerAmount() != null) {
            if (request.getRewardPerAmount()
                    .compareTo(BigDecimal.ZERO) <= 0) {
                throw new LimitNumberOutException(
                        "금액은 0원보다 커야 합니다.");
            }

            updates.put("rewardPerAmount",
                    request.getRewardPerAmount());
        }

        if (request.getRewardMaxQuantity() != null) {

            Long oldMax = reward.getMaxQuantity();
            Long oldRemain = reward.getRemainQuantity();
            Long newMax = request.getRewardMaxQuantity();

            if (oldMax == null || oldRemain == null
                    || newMax <= 0) {
                throw new LimitNumberOutException(
                        "수량을 확인할 수 없습니다.");
            }

            long alreadySelected = oldMax - oldRemain;

            if (newMax < alreadySelected) {
                throw new LimitNumberOutException(
                        "이미 신청된 수량보다 적게 수정할 수 없습니다.");
            }

            updates.put("maxQuantity", newMax);
            updates.put("remainQuantity",
                    newMax - alreadySelected);
        }

        if (!updates.isEmpty()) {
            updates.put("updatedAt",
                    LocalDateTime.now());

            rewardRepository.update(reward.getId(), updates)
                    .orElseThrow(() -> new TransactionException(
                            "리워드 수정에 실패했습니다."));
            if (request.getRewardPerAmount() != null || request.getRewardMaxQuantity() != null) {
                recalculatePurposeAmount(project.getId(), false);
            }
        }
    }

    /**
     * 리워드 삭제 <br>
     * 메이커 본인만 가능, 후원 내역 있으면 삭제 불가
     * @param loginUserId 로그인한 유저 id
     * @param rewardId 리워드 id
     */
    public void deleteReward(
            Long loginUserId,
            Long rewardId) {

        if (loginUserId == null || rewardId == null) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        changeReward(rewardId, reward -> deleteRewardInTransaction(loginUserId, reward));
    }

    /** 트랜잭션 안에서 리워드 삭제 */
    private void deleteRewardInTransaction(Long loginUserId, Reward reward) {
        Long rewardId = reward.getId();
        Project project = reward.getProject();

        if (project == null
                || project.getMaker() == null
                || !loginUserId.equals(
                project.getMaker().getId())) {
            throw new InvalidRequestException("필수값이 누락됐습니다.");
        }

        // 후원 내역이 존재하면 삭제 제한
        for (Donate donate : donateRepository.findAll()) {
            if (donate.getReward() != null
                    && rewardId.equals(
                    donate.getReward().getId())) {
                throw new InvalidRequestException("필수값이 누락됐습니다.");
            }
        }

        if (!rewardRepository.delete(rewardId)) {
            throw new TransactionException("리워드 삭제에 실패했습니다.");
        }
        recalculatePurposeAmount(project.getId(), false);
    }

    private Reward findReward(Long rewardId) {
        return rewardRepository.findById(rewardId)
                .orElseThrow(() -> new NotFoundException("리워드를 찾을 수 없습니다."));
    }

    /** 리워드 변경 전 프로젝트 잠금 (동시 변경 방지) */
    private Project findProjectForUpdate(Long projectId) {
        return rewardRepository.findProjectForRewardChange(projectId)
                .orElseThrow(() -> new NotFoundException("프로젝트를 찾을 수 없습니다."));
    }

    /** 제공 예정일이 프로젝트 시작일보다 빠르면 예외 */
    private void validateProvideDate(Project project, LocalDateTime provideDate) {
        if (provideDate.toLocalDate().isBefore(project.getStartDate().toLocalDate())) {
            throw new LimitNumberOutException(
                    "리워드 제공 예정일은 프로젝트 시작일보다 빠를 수 없습니다.");
        }
    }

    /** 프로젝트 잠그고 리워드 다시 읽은 뒤 수정/삭제 실행 */
    private void changeReward(Long rewardId, Consumer<Reward> change) {
        Long projectId = findReward(rewardId).getProject().getId();
        tx.run(() -> {
            // 같은 프로젝트의 앞선 변경이 끝난 뒤 최신 리워드를 읽는다.
            findProjectForUpdate(projectId);
            change.accept(findReward(rewardId));
        });
    }

    /** 목표금액 재계산 (리워드 금액 * 최대 수량 합), submitForApproval이면 승인 대기로 변경 */
    private void recalculatePurposeAmount(Long projectId, boolean submitForApproval) {
        BigDecimal total = BigDecimal.ZERO;
        for (Reward reward : rewardRepository.findByProjectId(projectId)) {
            total = total.add(reward.getRewardPerAmount().multiply(BigDecimal.valueOf(reward.getMaxQuantity())));
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("purposeAmount", total);
        updates.put("updatedAt", LocalDateTime.now());
        if (submitForApproval) {
            updates.put("state", ProjectState.PENDING_APPROVAL);
        }

        projectRepository.update(projectId, updates)
                .orElseThrow(() -> new NotFoundException("프로젝트 목표금액 갱신에 실패했습니다."));
    }

    /**
     * 관리자 전체 리워드 조회
     * @return 전체 리워드 목록
     */
    public DataCollectionResponse<RewardData> getAllRewards() {
        return tx.execute(true, () -> {
            List<Reward> rewards =
                    rewardRepository.findAll();

            return toCollection(rewards);
        });
    }

    /**
     * 리워드 목록을 응답 DTO로 변환
     */
    private DataCollectionResponse<RewardData> toCollection(
            List<Reward> rewards) {

        List<RewardData> dtoList =
                Serializer.toDataList(
                        rewards, RewardData.class);

        return DataCollectionResponse.<RewardData>builder()
                .amount((long) dtoList.size())
                .datas(dtoList)
                .build();
    }

    /**
     * 리워드 이미지 조회
     * @param rewardId 리워드 id
     * @return 리워드 이미지
     */
    public ImageData getRewardImage(Long rewardId) {
        return tx.execute(true, () -> {
            Reward reward = rewardRepository.findById(rewardId)
                    .orElseThrow(NotFoundException::new);
            if (reward.getImgFile() == null || reward.getImgFile().length == 0) {
                throw new EmptyImageException();
            }
            return new ImageData(reward.getImgFile());
        });
    }
}
