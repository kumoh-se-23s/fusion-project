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

/**
 * 관리자가 거절된 펀딩을 관리하는 서비스 클래스
 * @since 2026-11-09
 * @author 김민규
 * @version 1.0
**/
@RequiredArgsConstructor
public class AdminDenyProjectControlService extends BaseService {
    private final ProjectRepository projectRepository;
    private final DenyProjectRepository denyProjectRepository;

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

    public DeleteResponse deleteDenyProject(Long denyProjectId) {
        return tx.execute(false, () -> {
            if (!denyProjectRepository.isExistById(denyProjectId)) {
                throw new NotFoundException("Not Exist DenyProject");
            }

            return new DeleteResponse(denyProjectRepository.delete(denyProjectId));
        });
    }
}
