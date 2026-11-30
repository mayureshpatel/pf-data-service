package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.auth.AuthenticationResponse;

public record AuthenticationResult(AuthenticationResponse response, IssuedRefreshToken refreshToken) {
}
