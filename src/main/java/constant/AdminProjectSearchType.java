package constant;

import exception.InvalidSearchTypeException;
import repository.Order;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum AdminProjectSearchType {
    //최신순
    DESC_CREATED_AT("DESC_CREATED_AT", Order.desc("createdAt")),

    //날짜순
    ASC_CREATED_AT("ASC_CREATED_AT", Order.asc("createdAt")),

    //총 펀딩 금액 오름차순
    ASC_DONATE_AMOUNT("ASC_DONATE_AMOUNT", Order.asc("donateAmount")),

    //총 펀딩 금액 내림차순
    DESC_DONATE_AMOUNT("DESC_DONATE_AMOUNT", Order.desc("donateAmount")),

    //달성률 오름차순
    ASC_ACHIEVEMENT_RATE("ASC_ACHIEVEMENT_RATE"),

    //달성률 내림차순
    DESC_ACHIEVEMENT_RATE("DESC_ACHIEVEMENT_RATE"),

    //서포터 수 오름차순
    ASC_SUPPORTER_COUNT("ASC_SUPPORTER_COUNT"),

    //서포터 수 오름차순
    DESC_SUPPORTER_COUNT("DESC_SUPPORTER_COUNT"),;

    private final String stringValue;
    private final Order order;

    public String getStringValue() {
        return stringValue;
    }

    public Optional<Order> getOrder() {
        return Optional.ofNullable(order);
    }

    private static final Map<String, AdminProjectSearchType> BY_STRING_VALUE =
        Arrays.stream(values())
                .collect(Collectors.toUnmodifiableMap(AdminProjectSearchType::getStringValue, Function.identity()));


    AdminProjectSearchType(String stringValue, Order order) {
        this.stringValue = stringValue;
        this.order = order;
    }
    AdminProjectSearchType(String stringValue) {
        this.stringValue = stringValue;
        this.order = null;
    }

    public static AdminProjectSearchType fromString(String stringValue) {
        if (stringValue == null || stringValue.isEmpty()) {
            return DESC_CREATED_AT;
        }

        AdminProjectSearchType adminProjectSearchType = BY_STRING_VALUE.get(stringValue);
        if (adminProjectSearchType == null) {
            throw new InvalidSearchTypeException(stringValue);
        }
        return adminProjectSearchType;
    }


}
