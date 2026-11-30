package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.user.User;

public record RenewedRefreshToken(User user, boolean rememberMe, Long maxAgeSeconds) {
}
