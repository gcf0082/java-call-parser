package com.myapp.service;

import com.myapp.model.Result;
import com.myapp.util.Logger;
import com.thirdparty.HttpClient;
import com.thirdparty.JsonParser;
import java.util.HashMap;
import java.util.Map;

public class UserService {
    private final Map<String, String> users = new HashMap<>();

    public Result createUser(String name, String email) {
        Logger.info("creating user: " + name);

        if (name == null || name.isEmpty()) {
            return Result.failure("name required");
        }

        String userId = "usr_" + System.currentTimeMillis();
        users.put(userId, name);

        String payload = JsonParser.toJson(Map.of("id", userId, "name", name, "email", email));
        String response = HttpClient.post("https://api.internal/users", payload);

        if (response.contains("ok")) {
            return Result.success(userId);
        } else {
            return Result.failure("remote error: " + response);
        }
    }

    public String findByName(String name) {
        for (Map.Entry<String, String> entry : users.entrySet()) {
            if (entry.getValue().equals(name)) {
                return entry.getKey();
            }
        }
        return null;
    }
}
