package repository;

import constant.ProjectState;
import model.domain.AppUser;
import model.domain.Category;
import model.domain.Project;

import java.util.List;
import java.util.Map;

public class CategoryRepository extends BaseRepositoryImpl<Category, Long>{
    public List<Category> findByIds(List<Long> ids){
        return find(
                Filter.builder()
                        .conditions(Map.of("id", ids))
                        .build()
        );
    }
    public List<Category> findByName(List<String> nameList) {
        return find(Filter.builder()
                .conditions(Map.of("name", nameList))
                .build()
        );
    }
    public List<Category> findByName(String name) {
        return find(Filter.builder()
                .conditions(Map.of("name", name))
                .build()
        );
    }
    public boolean isExistByName(String name) {
        return isExist(Filter.builder()
                .conditions(Map.of("name", name))
                .build()
        );
    }

    public List<Category> findByFilter(Integer limit, Sort sort) {
        Filter filter = Filter.builder()
                .sort(sort)
                .limit(limit)
                .build();

        return find(filter);
    }
}
