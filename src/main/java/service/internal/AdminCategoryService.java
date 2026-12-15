package service.internal;

import exception.AlreadyExistException;
import exception.NotFoundException;
import exception.NotNullException;
import lombok.RequiredArgsConstructor;
import model.Serializer;
import model.domain.Category;
import model.dto.CategoryData;
import model.dto.request.category.CategoryRequest;
import model.dto.response.DataCollectionResponse;
import model.dto.response.DeleteResponse;
import model.dto.response.IdResponse;
import model.dto.response.SingleDataResponse;
import repository.CategoryRepository;
import service.BaseService;

import java.util.List;


@RequiredArgsConstructor
public class AdminCategoryService extends BaseService {
    private final CategoryRepository categoryRepository;

    /**
     * 카테고리 등록.
     *
     * @param dto 카테고리 생성 정보
     * @return 생성된 카테고리 ID
     * @throws NotNullException 카테고리명이 null일 때
     * @throws AlreadyExistException 이미 존재하는 이름일 때
     */
    public IdResponse createCategory(CategoryRequest dto) {
        return tx.execute(() -> {
            Category category = Serializer.toDomain(dto, Category.class);
            if (dto.getName() == null) {
                throw new NotNullException("Category Name is Null.");
            }
            if (categoryRepository.isExistByName(dto.getName())) {
                throw new AlreadyExistException();
            }

            return new IdResponse(categoryRepository.create(category).getId());
        });
    }

    /**
     * 카테고리 단건 조회.
     *
     * @param categoryId 카테고리 ID
     * @return 카테고리 정보
     * @throws NotFoundException 카테고리가 없을 때
     */
    public SingleDataResponse<CategoryData> getCategory(long categoryId) {
        return tx.execute(true, () -> {

            Category category = categoryRepository.findById(categoryId)
                    .orElseThrow(() -> new NotFoundException("Not Exist Category"));

            return new SingleDataResponse<>(Serializer.toData(category, CategoryData.class));

        });
    }
    /**
     * 전체 카테고리 목록 조회.
     *
     * @param limit 최대 조회 개수
     * @return 카테고리 목록
     */
    public DataCollectionResponse<CategoryData> getAllCategory(Integer limit) {
        return tx.execute(true, () -> {
            List<Category> categories = categoryRepository.findAll(limit);

            return DataCollectionResponse.<CategoryData>builder()
                    .datas(Serializer.toDataList(categories, CategoryData.class))
                    .amount((long) categories.size())
                    .build();
        });
    }

    /**
     * 카테고리 수정.
     *
     * @param categoryId 카테고리 ID
     * @param dto 수정할 카테고리 정보
     * @return 수정된 카테고리 ID
     * @throws AlreadyExistException 중복된 카테고리명일 때
     * @throws NotFoundException 카테고리가 없을 때
     */
    public IdResponse editCategory(Long categoryId, CategoryRequest dto) {
        return tx.execute(false, () -> {


            if (dto.getName() != null && categoryRepository.isExistByName(dto.getName())) {
                throw new AlreadyExistException();
            }

            Category category = categoryRepository.update(categoryId, dto.toUpdateMap())
                    .orElseThrow(() -> new NotFoundException("Not Exist Category"));

            return new IdResponse(category.getId());
        });
    }

    /**
     * 카테고리 삭제.
     *
     * @param categoryId 카테고리 ID
     * @return 삭제 성공 여부
     * @throws NotFoundException 카테고리가 없을 때
     */
    public DeleteResponse deleteCategory(Long categoryId) {
        return tx.execute(false, () ->{
            if (!categoryRepository.isExistById(categoryId)) {
                throw new NotFoundException("Not Exist Category");
            }

            return new DeleteResponse(categoryRepository.delete(categoryId));
        });
    }



}
