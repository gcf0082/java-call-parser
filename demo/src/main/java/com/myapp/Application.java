package com.myapp;

import com.myapp.service.UserService;
import com.myapp.util.Logger;
import com.myapp.model.Result;
import com.thirdparty.HttpClient;

public class Application {
    public static void main(String[] args) {
        Logger.info("app started");

        UserService userService = new UserService();
        Result result = userService.createUser("alice", "alice@example.com");

        if (result.isSuccess()) {
            HttpClient.post("https://api.example.com/users", result.getData());
        }

        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Logger.error("sleep interrupted", e);
        }

        Logger.info("app finished");
    }
}
