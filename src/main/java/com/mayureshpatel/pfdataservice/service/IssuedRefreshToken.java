package com.mayureshpatel.pfdataservice.service;

public record IssuedRefreshToken(String rawToken, boolean rememberMe, Long maxAgeSeconds) {

    @Override
    public String toString() {
        return "IssuedRefreshToken[rememberMe=" + rememberMe + ", maxAgeSeconds=" + maxAgeSeconds + "]";
    }
}
