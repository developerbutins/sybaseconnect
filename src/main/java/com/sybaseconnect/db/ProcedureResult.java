package com.sybaseconnect.db;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ProcedureResult {
    private final Integer returnStatus;
    private final Map<String, Object> outValues;
    private final List<QueryResult> resultSets;

    public ProcedureResult(Integer returnStatus, Map<String, Object> outValues, List<QueryResult> resultSets) {
        this.returnStatus = returnStatus;
        this.outValues = Collections.unmodifiableMap(new LinkedHashMap<String, Object>(outValues));
        this.resultSets = Collections.unmodifiableList(new ArrayList<QueryResult>(resultSets));
    }

    public Integer getReturnStatus() {
        return returnStatus;
    }

    public Map<String, Object> getOutValues() {
        return outValues;
    }

    public List<QueryResult> getResultSets() {
        return resultSets;
    }
}

