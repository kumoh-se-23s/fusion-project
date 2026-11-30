package service.internal;

import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.DenyProject;
import model.dto.DenyProjectData;
import model.dto.response.DataCollectionResponse;
import model.dto.response.SingleDataResponse;
import repository.DenyProjectRepository;
import repository.ProjectRepository;
import service.BaseService;

import java.util.List;

/**
 * 관리자가 거절된 펀딩을 조회하는 서비스 클래스
 * @since 2026-11-09
 * @author 김민규
 * @version 1.0
**/
@RequiredArgsConstructor
public class AdminDenyProjectQueryService extends BaseService {
    private final DenyProjectRepository denyProjectRepository;
    private final ProjectRepository projectRepository;

    public SingleDataResponse<DenyProjectData> getDenyProject(Long denyProjectId) {
        return tx.execute(true, () -> {
            DenyProject denyProject = denyProjectRepository.findById(denyProjectId)
                    .orElseThrow(NotFoundException::new);

            return new SingleDataResponse<>(
                    Serializer.toData(denyProject, DenyProjectData.class)
            );
        });
    }

    public DataCollectionResponse<DenyProjectData> getAllDenyProject(int limit) {
        return tx.execute(true, () -> {
            List<DenyProject> denyProjectList = denyProjectRepository.findAll(limit);

            return DataCollectionResponse.<DenyProjectData>builder()
                    .datas(Serializer.toDataList(denyProjectList, DenyProjectData.class))
                    .amount((long) denyProjectList.size())
                    .build();
        });
    }
    public DataCollectionResponse<DenyProjectData> getDenyProjectByProject(Long projectId) {
        return tx.execute(true, () -> {
            if (projectRepository.isExistById(projectId)) {
                throw new NotFoundException("Not Found Project");
            }
            List<DenyProject> denyProjectList = denyProjectRepository.findByProject(projectId);
            if (denyProjectList.isEmpty()) {
                throw new NotFoundException("Not Found Deny Project");
            }
            return DataCollectionResponse.<DenyProjectData>builder()
                    .datas(Serializer.toDataList(denyProjectList, DenyProjectData.class))
                    .amount((long) denyProjectList.size())
                    .build();
        });
    }

}
