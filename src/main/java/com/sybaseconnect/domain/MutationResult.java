package com.sybaseconnect.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MutationResult {
    private final String operation;
    private final String objectType;
    private final String objectName;
    private final int affectedRows;

    public MutationResult(String operation, String objectType, String objectName, int affectedRows) {
        this.operation = operation;
        this.objectType = objectType;
        this.objectName = objectName;
        this.affectedRows = affectedRows;
    }

    public String getOperation() {
        return operation;
    }

    public String getObjectType() {
        return objectType;
    }

    public String getObjectName() {
        return objectName;
    }

    public int getAffectedRows() {
        return affectedRows;
    }
}
