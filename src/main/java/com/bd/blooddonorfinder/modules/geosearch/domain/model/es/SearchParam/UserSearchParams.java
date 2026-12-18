package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.QueryModel.UserQueryModel;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serializable;

@Data
@NoArgsConstructor
@SuperBuilder
public class UserSearchParams implements Serializable {

    @NotNull(message = "queryModel is required")
    private UserQueryModel queryModel;

    @Min(value = 0, message = "start must be zero or greater")
    private Integer start;

    @Min(value = 1, message = "length must be at least 1")
    @Max(value = 100, message = "length must not exceed 100")
    private Integer length;

    private Object[] searchAfter;

    /** Further filters and the order; none when null. */
    private DonorFilters filters;

    @JsonIgnore
    public int getPage() {
        if (length == null || length == 0) {
            throw new IllegalArgumentException("Page length can't be 0");
        }
        if (start == null || start < 0) {
            start = 0;
        }
        return start / length;
    }
}
