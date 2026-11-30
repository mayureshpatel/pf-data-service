package com.mayureshpatel.pfdataservice.repository;

import com.mayureshpatel.pfdataservice.exception.SqlLoadException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class SqlLoader {

    private final ConcurrentMap<String, String> queryCache = new ConcurrentHashMap<>();

    public String load(String path) {
        return queryCache.computeIfAbsent(path, this::loadFromFile);
    }

    private String loadFromFile(String path) {
        try {
            ClassPathResource resource = new ClassPathResource(path);
            return StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new SqlLoadException("Failed to load SQL query from: " + path, e);
        }
    }

    public void clearCache() {
        queryCache.clear();
    }
}
