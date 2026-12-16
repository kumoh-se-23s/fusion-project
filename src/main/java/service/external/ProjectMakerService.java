package service.external;

import constant.ProjectState;
import exception.*;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.*;
import model.dto.DenyProjectData;
import model.dto.ProjectData;
import model.dto.request.project.CreateProjectRequest;
import model.dto.request.project.EditProjectRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.Donate.DonateInfoResponse;
import model.dto.response.Donate.DonateUserResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import model.dto.response.project.ProjectInfoResponse;
import model.dto.response.reward.RewardInfoResponse;
import model.dto.response.reward.RewardDonateResponse;
import model.dto.response.project.ProjectRewardResponse;
import model.dto.response.user.UserAddressResponse;
import repository.*;
import service.BaseService;
import util.ImageCompressor;

import java.time.LocalDate;
import java.util.*;


@RequiredArgsConstructor
public class ProjectMakerService extends BaseService {
    private final ProjectRepository projectRepository;
    private final DonateRepository donateRepository;
    private final RewardRepository rewardRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final DenyProjectRepository denyProjectRepository;

    /**
     * 메이커의 전체 프로젝트별 리워드 및 후원자 배송지 목록 조회.
     *
     * @param makerId 메이커 ID
     * @return 프로젝트별 리워드 및 후원자 배송지 목록
     */
    public DataCollectionResponse<ProjectRewardResponse> getProjectsByReward(Long makerId) {
        return tx.execute(true, () -> {
            List<Project> projectList = projectRepository.findByUserId(makerId);

            List<Reward> rewardList = rewardRepository.findByProjects(projectList);
            List<Donate> donateList = donateRepository.findByRewards(rewardList);

            Map<Long, List<DonateUserResponse>> rewardIdSet = new HashMap<>();

            Map<Long, List<RewardDonateResponse>> projectIdSet = new HashMap<>();

            List<ProjectRewardResponse> projectRewardResponseList = new ArrayList<>();

            for (Donate donate : donateList) {
                //탈퇴한 사용자의 후원은 배송지가 없으므로 제외
                if (donate.getUser() == null) {
                    continue;
                }

                DonateInfoResponse donateInfoResponse = Serializer.toData(donate, DonateInfoResponse.class);
                UserAddressResponse userAddressResponse = Serializer.toData(donate.getUser(), UserAddressResponse.class);

                rewardIdSet.computeIfAbsent(donate.getReward().getId(), k -> new ArrayList<>())
                    .add(new DonateUserResponse(donateInfoResponse, userAddressResponse));
                }

            for (Reward reward : rewardList) {
                List<DonateUserResponse> donateUserResponses = rewardIdSet.getOrDefault(reward.getId(), List.of());
                DataCollectionResponse<DonateUserResponse> donateDtos = DataCollectionResponse.<DonateUserResponse>builder()
                        .datas(donateUserResponses)
                        .amount((long) donateUserResponses.size())
                        .build();
                RewardDonateResponse rewardDonateResponse = RewardDonateResponse.builder()
                                                                                .rewardInfoResponse(Serializer.toData(reward, RewardInfoResponse.class))
                                                                                .donateUserResponses(donateDtos)
                                                                                .build();

                projectIdSet.computeIfAbsent(reward.getProject().getId(), k -> new ArrayList<>())
                    .add(rewardDonateResponse);
            }

            for (Project project : projectList) {
                List<RewardDonateResponse> rewardDonateResponses = projectIdSet.getOrDefault(project.getId(), List.of());
                DataCollectionResponse<RewardDonateResponse> rewardDtos = DataCollectionResponse.<RewardDonateResponse>builder()
                        .datas(rewardDonateResponses)
                        .amount((long) rewardDonateResponses.size())
                        .build();

                ProjectRewardResponse projectRewardResponse = ProjectRewardResponse.builder()
                    .projectInfo(Serializer.toData(project, ProjectInfoResponse.class))
                    .rewards(rewardDtos)
                    .build();

                projectRewardResponseList.add(projectRewardResponse);
            }
            return DataCollectionResponse.<ProjectRewardResponse>builder()
                    .datas(projectRewardResponseList)
                    .amount((long) projectRewardResponseList.size())
                    .build();
        });
    }

    /**
     * 프로젝트 등록.
     *
     * @param makerId 메이커 ID
     * @param request 프로젝트 생성 정보
     * @return 생성된 프로젝트 ID
     * @throws NotFoundException 메이커나 카테고리가 없을 때
     * @throws NotNullException 시작일 또는 종료일이 null일 때
     * @throws OutOfRangeException 시작일·종료일 범위가 잘못됐을 때
     */
    public IdResponse createProject(Long makerId, CreateProjectRequest request) {
        return tx.execute(false, () -> {

            if (request.getImgFile() != null && request.getImgFile().length != 0) {
                request.setImgFile(ImageCompressor.compressImage(request.getImgFile()));
            }

            AppUser maker = userRepository.findById(makerId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Maker"));

            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new NotFoundException("Not Exist Category"));

            Project project = Serializer.toDomain(request, Project.class)
                    .toBuilder()
                    .maker(maker)
                    .category(category)
                    .build();

            if (project.getEndDate() == null || project.getStartDate() == null) {
                throw new NotNullException("Date is Null");
            }
            if (!LocalDate.now().atStartOfDay().isBefore(project.getStartDate())) {
                throw new OutOfRangeException("startDate must be after today");
            }
            if (!project.getEndDate().isAfter(project.getStartDate())) {
                throw new OutOfRangeException("endDate must be after startDate");
            }


            return new IdResponse(projectRepository.create(project).getId());

        });
    }

    /**
     * 메이커 본인 프로젝트 수정.
     *
     * @param makerId 메이커 ID
     * @param projectId 프로젝트 ID
     * @param request 수정할 정보
     * @return 수정된 프로젝트 ID
     * @throws NotFoundException 프로젝트나 카테고리가 없을 때
     * @throws InvalidUserException 본인 프로젝트가 아닐 때
     */
    public IdResponse editProject(Long makerId, Long projectId, EditProjectRequest request) {
        return tx.execute(false, () -> {
            Project project =  projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            if (!Objects.equals(project.getMaker().getId(), makerId)) {
                throw new InvalidUserException();
            }

            if (request.getProjectDataDTO().getImgFile() != null && request.getProjectDataDTO().getImgFile().length != 0) {
                request.getProjectDataDTO().setImgFile(ImageCompressor.compressImage(request.getProjectDataDTO().getImgFile()));
            }

            Map<String, Object> dtoMap = request.getProjectDataDTO().toUpdateMap();
            if (request.getCategoryId() != null) {
                if (!categoryRepository.isExistById(request.getCategoryId())) {
                    throw new NotFoundException("Not Found Category");
                }

                dtoMap.put("category", request.getCategoryId());
            }

            if (project.getState() == ProjectState.REJECTED) {
                dtoMap.put("state", ProjectState.PENDING_APPROVAL);
            }


            return new IdResponse(
                    projectRepository.update(projectId, dtoMap)
                            .orElseThrow(() -> new NotFoundException("Not Exist Project"))
                            .getId()
            );
        });
    }
    /**
     * 메이커가 등록한 프로젝트 목록 조회.
     *
     * @param makerId 메이커 ID
     * @return 프로젝트 목록
     */
    public DataCollectionResponse<ProjectData> getMakerProject(Long makerId) {
        return tx.execute(true, () -> {
            List<ProjectData> dtoList = Serializer.toDataList(projectRepository.findByUserId(makerId), ProjectData.class);

            return DataCollectionResponse.<ProjectData>builder()
                    .datas(dtoList)
                    .amount((long) dtoList.size())
                    .build();
        });
    }

    /**
     * 메이커 본인 프로젝트 삭제.
     *
     * @param makerId 메이커 ID
     * @param projectId 프로젝트 ID
     * @return 삭제 성공 여부
     * @throws NotFoundException 프로젝트가 없을 때
     * @throws InvalidUserException 본인 프로젝트가 아닐 때
     * @throws DonateExistException 후원 내역이 존재할 때
     */
    public DeleteResponse deleteMakerSelfProject(Long makerId, Long projectId) {
        return tx.execute(false, () -> {
            Project project =  projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            if (!Objects.equals(project.getMaker().getId(), makerId)) {
                throw new InvalidUserException();
            }
            List<Donate> donateList = donateRepository.findByRewards(rewardRepository.findByProjectId(projectId));

            if (!donateList.isEmpty()) {
                throw new DonateExistException();
            }

            return new DeleteResponse(projectRepository.delete(projectId));
        });
    }

    /**
     * 메이커 프로젝트의 거절 사유 목록 조회.
     *
     * @param makerId 메이커 ID
     * @return 거절 사유 목록
     */
    public DataCollectionResponse<DenyProjectData> getAllDenyProjects(Long makerId) {
        return tx.execute(true, () -> {
            List<Project> projectList = projectRepository.findByUserId(makerId);

            List<DenyProjectData> dtoList =
                    Serializer.toDataList(
                            denyProjectRepository.findByProject(projectList),
                            DenyProjectData.class
                    );

            return DataCollectionResponse.<DenyProjectData>builder()
                    .datas(dtoList)
                    .amount((long)dtoList.size())
                    .build();
        });
    }
    /**
     * 특정 프로젝트의 리워드별 후원자 배송지 조회.
     *
     * @param makerId 메이커 ID
     * @param projectId 프로젝트 ID
     * @return 프로젝트 리워드 및 후원자 배송지 정보
     * @throws NotFoundException 프로젝트가 없을 때
     * @throws InvalidUserException 본인 프로젝트가 아닐 때
     */
    public SingleDataResponse<ProjectRewardResponse> getProjectDonateAddress(Long makerId, Long projectId) {
        return tx.execute(true, () -> {
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));
            if (!Objects.equals(project.getMaker().getId(), makerId)) {
                throw new InvalidUserException();
            }

            List<Reward> rewardList = rewardRepository.findByProjectId(project.getId());
            List<Donate> donateList = donateRepository.findByRewards(rewardList);

            Map<Long, List<DonateUserResponse>> rewardIdSet = new HashMap<>();

            List<RewardDonateResponse> rewardDonateResponses = new ArrayList<>();

            for (Donate donate : donateList) {
                if (donate.getUser() == null) {
                    continue;
                }

                DonateInfoResponse donateInfoResponse = Serializer.toData(donate, DonateInfoResponse.class);
                UserAddressResponse userAddressResponse = Serializer.toData(donate.getUser(), UserAddressResponse.class);

                rewardIdSet.computeIfAbsent(donate.getReward().getId(), k -> new ArrayList<>())
                    .add(new DonateUserResponse(donateInfoResponse, userAddressResponse));
                }

            for (Reward reward : rewardList) {
                List<DonateUserResponse> donateUserResponses = rewardIdSet.getOrDefault(reward.getId(), List.of());
                DataCollectionResponse<DonateUserResponse> donateDtos = DataCollectionResponse.<DonateUserResponse>builder()
                        .datas(donateUserResponses)
                        .amount((long) donateUserResponses.size())
                        .build();
                RewardDonateResponse rewardDonateResponse = RewardDonateResponse.builder()
                                                                                .rewardInfoResponse(Serializer.toData(reward, RewardInfoResponse.class))
                                                                                .donateUserResponses(donateDtos)
                                                                                .build();

                rewardDonateResponses.add(rewardDonateResponse);
            }
            DataCollectionResponse<RewardDonateResponse> rewardDtos = DataCollectionResponse.<RewardDonateResponse>builder()
                        .datas(rewardDonateResponses)
                        .amount((long) rewardDonateResponses.size())
                        .build();

            ProjectRewardResponse projectRewardResponse = ProjectRewardResponse.builder()
                .projectInfo(Serializer.toData(project, ProjectInfoResponse.class))
                .rewards(rewardDtos)
                .build();

            return new SingleDataResponse<>(projectRewardResponse);
        });
    }
}
