package service.external;

import constant.AdminProjectSearchType;
import constant.CategorySearchType;
import constant.ProjectState;
import exception.InvalidSearchTypeException;
import exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.Category;
import model.domain.Donate;
import model.domain.Project;
import model.domain.Reward;
import model.dto.CategoryData;
import model.dto.ProjectData;
import model.dto.response.DataCollectionResponse;
import repository.CategoryRepository;
import repository.Order;
import repository.ProjectRepository;
import repository.Sort;
import service.BaseService;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class CategoryService extends BaseService {
    private final CategoryRepository categoryRepository;
    private final ProjectRepository projectRepository;

    public DataCollectionResponse<CategoryData> getAllCategory(Integer limit, String searchType) {
        return tx.execute(true, () -> {
            Integer limitValue = limit;

            CategorySearchType categorySearchType = CategorySearchType.fromString(searchType);

            Optional<Order> order = categorySearchType.getOrder();

            boolean isProjectCount =
                    categorySearchType == CategorySearchType.DESC_PROJECT_COUNT
                    || categorySearchType == CategorySearchType.ASC_PROJECT_COUNT;

            if (isProjectCount) {
                limitValue = null;
            }

            List<Category> categoryList = categoryRepository.findByFilter(
                    limitValue,
                    order.map(Sort::by).orElse(Sort.defaultSort()));

            if (categoryList.isEmpty()) {
                throw new NotFoundException();
            }

            if (order.isEmpty()) {
                if (isProjectCount) {
                    categoryList = sortByProjectCount(categoryList, categorySearchType, limit);
                } else {
                    throw new InvalidSearchTypeException("Not Implement Search Type");
                }
            }

            return DataCollectionResponse.<CategoryData>builder()
                    .datas(Serializer.toDataList(categoryList, CategoryData.class))
                    .amount((long) categoryList.size())
                    .build();
        });
    }

    private List<Category> sortByProjectCount(
            List<Category> categoryList,
            CategorySearchType categorySearchType,
            Integer limit) {
        List<Project> projectList = projectRepository.findByCategory(categoryList);
        projectList = projectList.stream()
                .filter(d ->
                        d.getState() == ProjectState.IN_PROGRESS
                        || d.getState() == ProjectState.COMPLETED
                        || d.getState() == ProjectState.APPROVED
                        || d.getState() == ProjectState.FAILED)
                .toList();

        Map<Long, Long> countMap = projectList.stream()
                .collect(Collectors.groupingBy(
                        d -> d.getCategory().getId(),
                        Collectors.counting()));

        Comparator<Category> comparator = Comparator.comparing(
                (Category c) -> countMap.getOrDefault(c.getId(), 0L));

        if (categorySearchType == CategorySearchType.DESC_PROJECT_COUNT) {
            comparator = comparator.reversed();
        }
        if (limit == null) {
            limit = categoryList.size();
        }
        return categoryList.stream()
                .sorted(comparator)
                .limit(limit)
                .toList();
    }
}
