package com.myapp.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Result {
    private final boolean success;
    private final String data;
    private final String error;

    private Result(boolean success, String data, String error) {
        this.success = success;
        this.data = data;
        this.error = error;
    }

    public static Result success(String data) {
        return new Result(true, data, null);
    }

    public static Result failure(String error) {
        return new Result(false, null, error);
    }

    public boolean isSuccess() { return success; }
    public String getData() { return data; }
    public String getError() { return error; }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new HashMap<>();
        m.put("success", success);
        m.put("data", data);
        m.put("error", error);
        return Collections.unmodifiableMap(m);
    }
}
