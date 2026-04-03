package com.sybaseconnect.db;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ProcedureCall {
    private final String name;
    private final List<ProcedureParam> parameters;

    public ProcedureCall(String name, List<ProcedureParam> parameters) {
        this.name = name;
        this.parameters = Collections.unmodifiableList(new ArrayList<ProcedureParam>(parameters));
    }

    public String getName() {
        return name;
    }

    public List<ProcedureParam> getParameters() {
        return parameters;
    }
}

