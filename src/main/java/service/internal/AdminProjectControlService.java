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


/**
 * 관리자 권한으로 프로젝트를 관리하는 서비스 클래스
 * @since 2026-11-08 완성
 * @author 김민규
 * @version 1.0
**/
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

    //4. 관리자가 메이커의 프로젝트 승인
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
    public DeleteResponse deleteProject(Long projectId) {
        return tx.execute(false, () -> {
            if (projectRepository.isExistById(projectId)) {
                return new DeleteResponse(projectRepository.delete(projectId));
            } else {
                return new DeleteResponse(false);
            }
        });
    }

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
    private void changeDonateDelivery(Long projectId) {
        List<Donate> projectDonates = donateRepository.findByRewards(rewardRepository.findByProjectId(projectId));

        Map<String, Object> dtoMap = new HashMap<>();
        dtoMap.put("state", true);

        for (Donate donate : projectDonates) {
            donateRepository.update(donate.getId(), dtoMap);
        }
    }

}
