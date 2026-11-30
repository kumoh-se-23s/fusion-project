package constant;

import exception.InvalidSearchTypeException;
import repository.Order;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum CategorySearchType {
    //최신순
    DESC_CREATED_AT("DESC_CREATED_AT", Order.desc("createdAt")),

    //날짜순
    ASC_CREATED_AT("ASC_CREATED_AT", Order.asc("createdAt")),

    //이름 내림차순
    DESC_NAME("DESC_NAME", Order.desc("name")),

    //이름 오름차순
    ASC_NAME("ASC_NAME", Order.asc("name")),

    //프로젝트 개수 오름차순
    ASC_PROJECT_COUNT("ASC_PROJECT_COUNT"),

    //프로젝트 내림차순
    DESC_PROJECT_COUNT("DESC_PROJECT_COUNT");

    private final String stringValue;
    private final Order order;

    public String getStringValue() {
        return stringValue;
    }

    public Optional<Order> getOrder() {
        return Optional.ofNullable(order);
    }

    private static final Map<String, CategorySearchType> BY_STRING_VALUE =
        Arrays.stream(values())
                .collect(Collectors.toUnmodifiableMap(CategorySearchType::getStringValue, Function.identity()));


    CategorySearchType(String stringValue, Order order) {
        this.stringValue = stringValue;
        this.order = order;
    }
    CategorySearchType(String stringValue) {
        this.stringValue = stringValue;
        this.order = null;
    }

    public static CategorySearchType fromString(String stringValue) {
        if (stringValue == null || stringValue.isEmpty()) {
            return DESC_PROJECT_COUNT;
        }

        CategorySearchType categorySearchType = BY_STRING_VALUE.get(stringValue);
        if (categorySearchType == null) {
            throw new InvalidSearchTypeException(stringValue);
        }
        return categorySearchType;
    }


}
