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


@RequiredArgsConstructor
public class AdminDenyProjectQueryService extends BaseService {
    private final DenyProjectRepository denyProjectRepository;
    private final ProjectRepository projectRepository;

    /**
     * 프로젝트 거절 이력 단건 조회.
     *
     * @param denyProjectId 거절 이력 ID
     * @return 거절 이력 정보
     * @throws NotFoundException 거절 이력이 없을 때
     */
    public SingleDataResponse<DenyProjectData> getDenyProject(Long denyProjectId) {
        return tx.execute(true, () -> {
            DenyProject denyProject = denyProjectRepository.findById(denyProjectId)
                    .orElseThrow(() -> new NotFoundException("Not Exist DenyProject"));

            return new SingleDataResponse<>(
                    Serializer.toData(denyProject, DenyProjectData.class)
            );
        });
    }

    /**
     * 전체 프로젝트 거절 이력 조회.
     *
     * @param limit 최대 조회 개수
     * @return 거절 이력 목록
     */
    public DataCollectionResponse<DenyProjectData> getAllDenyProject(int limit) {
        return tx.execute(true, () -> {
            List<DenyProject> denyProjectList = denyProjectRepository.findAll(limit);

            return DataCollectionResponse.<DenyProjectData>builder()
                    .datas(Serializer.toDataList(denyProjectList, DenyProjectData.class))
                    .amount((long) denyProjectList.size())
                    .build();
        });
    }
    /**
     * 특정 프로젝트의 거절 이력 목록 조회.
     *
     * @param projectId 프로젝트 ID
     * @return 거절 이력 목록
     * @throws NotFoundException 프로젝트가 없을 때
     */
    public DataCollectionResponse<DenyProjectData> getDenyProjectByProject(Long projectId) {
        return tx.execute(true, () -> {

            if (!projectRepository.isExistById(projectId)) {
                throw new NotFoundException("Not Exist Project");
            }

            List<DenyProject> denyProjectList = denyProjectRepository.findByProject(projectId);

            return DataCollectionResponse.<DenyProjectData>builder()
                    .datas(Serializer.toDataList(denyProjectList, DenyProjectData.class))
                    .amount((long) denyProjectList.size())
                    .build();
        });
    }

}
