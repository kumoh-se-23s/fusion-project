package service.external;

import exception.AlreadyExistException;
import exception.NotFoundException;
import exception.NotNullException;
import lombok.RequiredArgsConstructor;
import model.domain.AppUser;
import model.domain.Project;
import model.domain.ProjectLike;
import model.dto.request.like.LikeRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import repository.ProjectLikeRepository;
import repository.ProjectRepository;
import repository.UserRepository;
import service.BaseService;

import java.util.Optional;


/**
 * 프로젝트의 좋아요를 관리하는 서비스 클래스
 * @since 2026-11-05 완성
 * @author 김민규
 * @version 1.0
**/
@RequiredArgsConstructor
public class ProjectLikeService extends BaseService {

    private final ProjectLikeRepository projectLikeRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;

    public IdResponse createProjectLike(Long projectId, Long userId, LikeRequest request) {
        return tx.execute(() -> {
            Project project = projectRepository.findById(projectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            AppUser user = userRepository.findById(userId)
                    .orElseThrow(() -> new NotFoundException("Not Exist User"));

            updateLikeValue(project, request.getLikeType(), 1);

            return new IdResponse(
                    projectLikeRepository.create(
                            ProjectLike.builder()
                                    .likeType(request.getLikeType())
                                    .project(project)
                                    .user(user)
                                    .build()
                    ).getId()

            );

        });
    }

    public IdResponse editProjectLike(Long projectId, Long userId, LikeRequest request) {
        return tx.execute(() -> {
            ProjectLike projectLike = projectLikeRepository.findByProjectAndUser(projectId, userId).stream()
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Not Exist ProjectLike"));

            if (projectLike.getLikeType() == request.getLikeType()) {
                //테스트 오류 안나게 하려면 변경
//                return projectLike.getId();
                throw new AlreadyExistException("Same Like Type");
            }
            Project project = updateLikeValue(projectLike.getProject(), projectLike.getLikeType(), -1);
            project = updateLikeValue(project, request.getLikeType(), 1);

            projectLike =  projectLikeRepository.update(projectLike.getId(), request.toUpdateMap())
                    .orElseThrow(() -> new NotFoundException("Not Exist ProjectLike"));

            return new IdResponse(projectLike.getId());
        });
    }
    public DeleteResponse deleteProjectLike(Long projectId, Long userId) {
        return tx.execute(() -> {
            ProjectLike projectLike = projectLikeRepository.findByProjectAndUser(projectId, userId).stream()
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Not Exist ProjectLike"));

            updateLikeValue(projectLike.getProject(), projectLike.getLikeType(), -1);

            return new DeleteResponse(projectLikeRepository.delete(projectLike.getId()));
        });
    }

    private Project updateLikeValue(Project project, Boolean likeType, int change) {
        if (likeType == null) {
            throw new NotNullException("LikeType is Null");
        }
        Long current = likeType ? project.getLikeCount() : project.getDislikeCount();
        current += change;

        Optional<Project> result;
        if (likeType) {
            result =  projectRepository.updateByLike(project.getId(), Math.max(current, 0L));
        } else {
            result = projectRepository.updateByDislike(project.getId(), Math.max(current, 0L));
        }
        return result.orElseThrow(() -> new NotFoundException("Not Exist Project"));

    }
}

