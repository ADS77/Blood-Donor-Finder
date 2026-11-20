package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchRange implements Serializable {
    private String min;
    private String max;

}
