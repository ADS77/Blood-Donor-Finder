package com.bd.blooddonorfinder.payload.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@NoArgsConstructor
public class SuccessDetails<T> implements Serializable {
    private T data;
    private String message;
    private String template;
    private String redirect;
    private int totalCount;

    public SuccessDetails(T data){
         this.data = data;
         this.totalCount = sizeOf(data);
     }

    public SuccessDetails(T data, String message) {
        this.data = data;
        this.message = message;
        this.totalCount = sizeOf(data);
    }

    private static int sizeOf(Object data) {
        return data instanceof java.util.Collection<?> collection ? collection.size() : 1;
    }
}
