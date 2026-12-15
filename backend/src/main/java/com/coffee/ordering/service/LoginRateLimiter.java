package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.Map;

@Component
public class LoginRateLimiter {
    private record Window(long start, int count) { }
    private final Map<String, Window> windows = new HashMap<>();
    public synchronized void check(String ip) {
        long now = System.currentTimeMillis();
        windows.entrySet().removeIf(e -> now - e.getValue().start() > 60000);
        Window window = windows.get(ip);
        if (windows.size() >= 10000 && window == null || window != null && window.count() >= 15) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, 42900, "登录请求过于频繁，请稍后重试");
        }
        windows.put(ip, window == null ? new Window(now, 1) : new Window(window.start(), window.count() + 1));
    }
}
