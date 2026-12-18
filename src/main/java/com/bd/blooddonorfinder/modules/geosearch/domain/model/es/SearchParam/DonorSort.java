package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam;

/** Order of donor search results; distance breaks ties in every order. */
public enum DonorSort {
    NEAREST,
    /** Best rated first; donors without ratings last. */
    RATING,
    /** Most donations first; donors who keep their count private last. */
    DONATIONS
}
