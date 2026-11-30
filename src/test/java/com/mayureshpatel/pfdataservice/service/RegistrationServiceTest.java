package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.auth.AuthenticationResponse;
import com.mayureshpatel.pfdataservice.dto.user.RegistrationRequest;
import com.mayureshpatel.pfdataservice.exception.UserAlreadyExistsException;
import com.mayureshpatel.pfdataservice.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RegistrationService Unit Tests")
class RegistrationServiceTest {

    @Mock
    private UserService userService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private RegistrationService registrationService;

    private static final String USERNAME = "testuser";
    private static final String EMAIL = "test@example.com";
    private static final String PASSWORD = "Password1!";
    private static final String ENCODED_PASSWORD = "encoded-password";
    private static final String TOKEN = "jwt-token";

    @Nested
    @DisplayName("register")
    class RegisterTests {

        @Test
        @DisplayName("should register user successfully when inputs are valid and unique")
        void shouldRegisterSuccessfully() {
            RegistrationRequest request = RegistrationRequest.builder()
                    .username(USERNAME)
                    .email(EMAIL)
                    .password(PASSWORD)
                    .build();

            when(userService.isUserExistsByUsername(USERNAME)).thenReturn(false);
            when(userService.isUserExistsByEmail(EMAIL)).thenReturn(false);
            when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
            when(jwtService.generateToken(anyMap(), any())).thenReturn(TOKEN);
            IssuedRefreshToken issued = new IssuedRefreshToken("raw", false, null);
            when(userService.insert(any())).thenReturn(5);
            when(refreshTokenService.issue(any(), eq(false))).thenReturn(issued);

            AuthenticationResult result = registrationService.register(request);
            AuthenticationResponse response = result.response();

            assertNotNull(response);
            assertEquals(TOKEN, response.token());
            assertSame(issued, result.refreshToken());
            verify(refreshTokenService).issue(argThat(u -> u.getId() == 5L), eq(false));
            verify(userService).insert(argThat(user ->
                    USERNAME.equals(user.getUsername()) &&
                            EMAIL.equals(user.getEmail()) &&
                            ENCODED_PASSWORD.equals(user.getPasswordHash())
            ));
            verify(jwtService).generateToken(argThat(claims ->
                    EMAIL.equals(claims.get("email"))
            ), any());
        }

        @Test
        @DisplayName("should throw UserAlreadyExistsException when username already exists")
        void shouldThrowWhenUsernameExists() {
            RegistrationRequest request = RegistrationRequest.builder()
                    .username(USERNAME)
                    .build();
            when(userService.isUserExistsByUsername(USERNAME)).thenReturn(true);

            UserAlreadyExistsException ex = assertThrows(UserAlreadyExistsException.class, () -> registrationService.register(request));
            assertEquals("Username already exists", ex.getMessage());
            verify(userService, never()).insert(any());
        }

        @Test
        @DisplayName("should throw UserAlreadyExistsException when email already exists")
        void shouldThrowWhenEmailExists() {
            RegistrationRequest request = RegistrationRequest.builder()
                    .username(USERNAME)
                    .email(EMAIL)
                    .build();
            when(userService.isUserExistsByUsername(USERNAME)).thenReturn(false);
            when(userService.isUserExistsByEmail(EMAIL)).thenReturn(true);

            UserAlreadyExistsException ex = assertThrows(UserAlreadyExistsException.class, () -> registrationService.register(request));
            assertEquals("Email already exists", ex.getMessage());
            verify(userService, never()).insert(any());
        }

        @Test
        @DisplayName("should reject registration when the honeypot field is filled")
        void shouldRejectWhenHoneypotFilled() {
            RegistrationRequest request = RegistrationRequest.builder()
                    .username(USERNAME)
                    .email(EMAIL)
                    .password(PASSWORD)
                    .website("http://spam.example.com")
                    .build();

            assertThrows(IllegalArgumentException.class, () -> registrationService.register(request));
            verify(userService, never()).isUserExistsByUsername(any());
            verify(userService, never()).insert(any());
        }

        @Test
        @DisplayName("should register successfully when the honeypot field is blank")
        void shouldRegisterWhenHoneypotBlank() {
            RegistrationRequest request = RegistrationRequest.builder()
                    .username(USERNAME)
                    .email(EMAIL)
                    .password(PASSWORD)
                    .website("")
                    .build();

            when(userService.isUserExistsByUsername(USERNAME)).thenReturn(false);
            when(userService.isUserExistsByEmail(EMAIL)).thenReturn(false);
            when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
            when(jwtService.generateToken(anyMap(), any())).thenReturn(TOKEN);

            AuthenticationResponse response = registrationService.register(request).response();

            assertNotNull(response);
            assertEquals(TOKEN, response.token());
        }
    }
}
