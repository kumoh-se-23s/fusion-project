package service.internal;

import constant.ProjectState;
import constant.Role;
import exception.*;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.*;
import model.dto.request.project.AdminProjectRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import repository.*;
import service.BaseService;
import util.ImageCompressor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;


@RequiredArgsConstructor
public class AdminProjectControlService extends BaseService {
    private final ProjectRepository projectRepository;
    private final DonateRepository donateRepository;
    private final RewardRepository rewardRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProjectLikeRepository projectLikeRepository;
    private final UserRoleRelationRepository userRoleRelationRepository;
    private final UserRoleRepository userRoleRepository;

    /**
     * 승인 대기 프로젝트 승인 처리.
     *
     * @param projectId 프로젝트 ID
     * @return 승인된 프로젝트 ID
     * @throws NotFoundException 프로젝트가 없을 때
     * @throws NotPendingProjectException 승인 대기 상태가 아닐 때
     */
    public IdResponse updateProjectApprove(Long projectId) {
        return tx.execute(false, () -> {
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            if (project.getState() != ProjectState.PENDING_APPROVAL) {
                throw new NotPendingProjectException();
            }
            Project approved = projectRepository.updateByApprove(project.getId())
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            boolean isMaker = userRoleRelationRepository.findByUserId(approved.getMaker().getId())
                        .stream().anyMatch(u -> u.getRole().getRole() == Role.MAKER);

            if (!isMaker) {
                Optional<UserRole> userRole = userRoleRepository.findByRole(Role.MAKER);
                userRole.ifPresent(role -> userRoleRelationRepository.create(
                        UserRoleRelation.builder()
                                .user(approved.getMaker())
                                .role(role)
                                .build()
                ));

            }

            return new IdResponse(approved.getId());
        });
    }
    /**
     * 관리자 프로젝트 등록.
     *
     * @param request 프로젝트 생성 정보
     * @return 생성된 프로젝트 ID
     * @throws NotFoundException 메이커나 카테고리가 없을 때
     * @throws NotNullException 시작일 또는 종료일이 null일 때
     * @throws OutOfRangeException 시작일·종료일 범위가 잘못됐을 때
     */
    public IdResponse createProject(AdminProjectRequest request) {
        return tx.execute(false, () -> {

            AppUser maker = userRepository.findById(request.getMakerId())
                    .orElseThrow(() -> new NotFoundException("Not Exist Maker"));


            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new NotFoundException("Not Exist Category"));

            if (request.getRequest().getImgFile() != null && request.getRequest().getImgFile().length != 0) {
                request.getRequest().setImgFile(ImageCompressor.compressImage(request.getRequest().getImgFile()));
            }

            Project project = Serializer.toDomain(request.getRequest(), Project.class)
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
     * 관리자 프로젝트 수정.
     *
     * @param projectId 프로젝트 ID
     * @param request 수정할 정보
     * @return 수정된 프로젝트 ID
     * @throws NotFoundException 프로젝트, 카테고리 또는 메이커가 없을 때
     */
    public IdResponse editProject(Long projectId, AdminProjectRequest request) {
        return tx.execute(false, () -> {
            Map<String, Object> dtoMap = new HashMap<>();

            if (request.getCategoryId() != null) {
                if (!categoryRepository.isExistById(request.getCategoryId())) {
                    throw new NotFoundException("Not Exist Category");
                }
                dtoMap.put("category", request.getCategoryId());
            }

            if (request.getMakerId() != null) {
                if (!userRepository.isExistById(request.getMakerId())) {
                    throw new NotFoundException("Not Exist Maker");
                }

                dtoMap.put("maker", request.getMakerId());
            }


            if (request.getRequest() != null) {
                if (request.getRequest().getImgFile() != null && request.getRequest().getImgFile().length != 0) {
                    request.getRequest().setImgFile(ImageCompressor.compressImage(request.getRequest().getImgFile()));
                }

                dtoMap.putAll(request.getRequest().toUpdateMap());

                if (request.getRequest().getState() == ProjectState.COMPLETED) {
                    changeDonateDelivery(projectId);
                }
            }

            return new IdResponse(
                    projectRepository.update(projectId, dtoMap)
                            .orElseThrow(() -> new NotFoundException("Not Exist Project"))
                            .getId()
            );
        });
    }
    /**
     * 프로젝트 삭제.
     *
     * @param projectId 프로젝트 ID
     * @return 삭제 성공 여부
     */
    public DeleteResponse deleteProject(Long projectId) {
        return tx.execute(false, () -> {
            if (projectRepository.isExistById(projectId)) {
                return new DeleteResponse(projectRepository.delete(projectId));
            } else {
                return new DeleteResponse(false);
            }
        });
    }

    /**
     * 프로젝트의 좋아요/싫어요 이력 일괄 삭제.
     *
     * @param projectId 프로젝트 ID
     * @return 삭제 성공 여부
     * @throws NotFoundException 프로젝트가 없을 때
     */
    public DeleteResponse deleteProjectAllLikes(Long projectId) {
        return tx.execute(() -> {
            boolean result = true;
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            List<ProjectLike> projectLikeList = projectLikeRepository.findByProject(projectId);
            Long projectLikeCount = project.getLikeCount();
            Long projectDislikeCount = project.getDislikeCount();
            for (ProjectLike projectLike : projectLikeList) {
                Boolean projectType = projectLike.getLikeType();

                if (!projectLikeRepository.delete(projectLike.getId())) {
                    result = false;
                } else {
                    if (projectType) {
                        projectLikeCount -= 1;
                    } else {
                        projectDislikeCount -= 1;
                    }
                }
            }
            projectRepository.updateByLike(project.getId(), projectLikeCount);
            projectRepository.updateByDislike(project.getId(), projectDislikeCount);

            return new DeleteResponse(result);
        });
    }

    /**
     * 마감일이 지난 프로젝트 일괄 종료 처리.
     *
     * @return 처리된 프로젝트 수
     */
    public int closeExpiredProject() {
        return tx.execute(false, () -> {
            List<Project> expired =
                    projectRepository.findExpired(LocalDateTime.now());

            for (Project project : expired) {
                ProjectState result =
                        project.getDonateAmount().compareTo(project.getPurposeAmount()) >= 0
                                ? ProjectState.COMPLETED  // 목표액과 같아도 성공
                                : ProjectState.FAILED;

                projectRepository.update(project.getId(), Map.of("state", result));
                if (result == ProjectState.COMPLETED) {
                    changeDonateDelivery(project.getId());
                }
            }

            return expired.size();
        });
    }

    /**
     * 시작일이 지난 프로젝트 일괄 시작 처리.
     *
     * @return 처리된 프로젝트 수
     */
    public int openReadyProject() {
        return tx.execute(false, () -> {
            List<Project> readyToOpen =
                    projectRepository.findReadyToOpen(LocalDateTime.now());

            for (Project project : readyToOpen) {
                projectRepository.update(project.getId(), Map.of("state", ProjectState.IN_PROGRESS));
            }

            return readyToOpen.size();
        });
    }

    /**
     * 해당 프로젝트 후원 내역의 배송 상태를 완료로 일괄 변경.
     */
    private void changeDonateDelivery(Long projectId) {
        List<Donate> projectDonates = donateRepository.findByRewards(rewardRepository.findByProjectId(projectId));

        Map<String, Object> dtoMap = new HashMap<>();
        dtoMap.put("state", true);

        for (Donate donate : projectDonates) {
            donateRepository.update(donate.getId(), dtoMap);
        }
    }

}
