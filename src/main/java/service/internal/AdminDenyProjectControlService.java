package service.internal;

import constant.ProjectState;
import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.domain.DenyProject;
import model.domain.Project;
import model.dto.request.deny_project.DenyProjectRequest;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import repository.DenyProjectRepository;
import repository.ProjectRepository;
import service.BaseService;

import java.util.Map;


@RequiredArgsConstructor
public class AdminDenyProjectControlService extends BaseService {
    private final ProjectRepository projectRepository;
    private final DenyProjectRepository denyProjectRepository;

    /**
     * 프로젝트 거절 처리 및 사유 등록.
     *
     * @param projectId 프로젝트 ID
     * @param dto 거절 사유 정보
     * @return 생성된 거절 이력 ID
     * @throws NotFoundException 프로젝트가 없을 때
     */
    public IdResponse createDenyProject(Long projectId, DenyProjectRequest dto) {
        return tx.execute(false, () -> {
            Project project = projectRepository.update(projectId, Map.of("state", ProjectState.REJECTED))
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));


            DenyProject denyProject = DenyProject.builder()
                    .project(project)
                    .reason(dto.getDenyReason())
                    .build();

            return new IdResponse(
                denyProjectRepository.create(denyProject)
                    .getId()
            );
        });
    }

    /**
     * 프로젝트 거절 사유 수정.
     *
     * @param denyProjectId 거절 이력 ID
     * @param dto 수정할 거절 사유
     * @return 수정된 거절 이력 ID
     * @throws NotFoundException 거절 이력이나 프로젝트가 없을 때
     */
    public IdResponse editDenyProject(Long denyProjectId, DenyProjectRequest dto) {
        return tx.execute(false, () -> {
            DenyProject denyProject =  denyProjectRepository.update(denyProjectId, dto.toUpdateMap())
                        .orElseThrow(() -> new NotFoundException("Not Exist DenyProject"));

            //프로젝트가 이미 삭제된 경우 오류 처리 -> 트랜잭션 롤백을 통해 denyProject도 변경이 되지 않음
            projectRepository.update(denyProject.getProject().getId(), Map.of("state", ProjectState.REJECTED))
                    .orElseThrow(() -> new NotFoundException("Not Exist Project"));

            return new IdResponse(denyProject.getId());
        });
    }

    /**
     * 프로젝트 거절 이력 삭제.
     *
     * @param denyProjectId 거절 이력 ID
     * @return 삭제 성공 여부
     * @throws NotFoundException 거절 이력이 없을 때
     */
    public DeleteResponse deleteDenyProject(Long denyProjectId) {
        return tx.execute(false, () -> {
            if (!denyProjectRepository.isExistById(denyProjectId)) {
                throw new NotFoundException("Not Exist DenyProject");
            }

            return new DeleteResponse(denyProjectRepository.delete(denyProjectId));
        });
    }
}
