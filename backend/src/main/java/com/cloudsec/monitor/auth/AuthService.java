package com.cloudsec.monitor.auth;

import com.cloudsec.monitor.auth.dto.*;
import com.cloudsec.monitor.blocklist.IpBlocklistFilter;
import com.cloudsec.monitor.blocklist.IpBlocklistService;
import com.cloudsec.monitor.common.exception.ApiException;
import com.cloudsec.monitor.common.exception.ErrorCode;
import com.cloudsec.monitor.event.EventIngestionService;
import com.cloudsec.monitor.security.JwtService;
import com.cloudsec.monitor.user.Role;
import com.cloudsec.monitor.user.User;
import com.cloudsec.monitor.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCKOUT_MINUTES = 15;
    private static final String DUMMY_HASH = "$2a$10$wK1.wP5gXn6uLSm8V9rOaeDfZ57EwG5w/G9G4e7YyW9zV5q8L7u5G";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final MfaService mfaService;
    private final EventIngestionService eventIngestionService;
    private final ObjectProvider<HttpServletRequest> requestProvider;
    private final ObjectProvider<IpBlocklistFilter> ipBlocklistFilterProvider;
    private final long accessExpirationMinutes;

    // Cache for short-lived MFA pending sessions: mfaToken -> userId
    private final ConcurrentHashMap<String, MfaPendingSession> mfaPendingSessions = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            MfaService mfaService,
            EventIngestionService eventIngestionService,
            ObjectProvider<HttpServletRequest> requestProvider,
            ObjectProvider<IpBlocklistFilter> ipBlocklistFilterProvider,
            @Value("${app.jwt.access-token-expiration-minutes:15}") long accessExpirationMinutes
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.mfaService = mfaService;
        this.eventIngestionService = eventIngestionService;
        this.requestProvider = requestProvider;
        this.ipBlocklistFilterProvider = ipBlocklistFilterProvider;
        this.accessExpirationMinutes = accessExpirationMinutes;
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            MfaService mfaService,
            long accessExpirationMinutes
    ) {
        this(userRepository, passwordEncoder, jwtService, refreshTokenService, mfaService, null, null, null, accessExpirationMinutes);
    }

    private void recordAuthEvent(String eventType, String severity, String username, String details) {
        if (eventIngestionService == null) {
            return;
        }
        try {
            String clientIp = "127.0.0.1";
            if (requestProvider != null) {
                HttpServletRequest req = requestProvider.getIfAvailable();
                if (req != null) {
                    IpBlocklistFilter filter = ipBlocklistFilterProvider != null ? ipBlocklistFilterProvider.getIfAvailable() : null;
                    clientIp = filter != null
                            ? filter.resolveClientIp(req)
                            : IpBlocklistService.normalizeIp(req.getRemoteAddr());
                }
            }
            eventIngestionService.recordInternalEvent(
                    eventType,
                    severity,
                    clientIp,
                    username,
                    "cloudsec-auth",
                    details
            );
        } catch (Exception ignored) {
        }
    }

    @Transactional
    public UserResponse signup(SignupRequest request) {
        String pwd = request.getPassword() != null ? request.getPassword() : "";
        if (pwd.length() < 8 || pwd.length() > 72) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must be at least 8 characters");
        }
        if (!pwd.matches(".*[A-Z].*")) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must contain at least one capital letter (A-Z)");
        }
        if (!pwd.matches(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?~`].*")) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must contain at least one special character (!@#$...)");
        }
        if (pwd.equalsIgnoreCase(request.getEmail())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must be different from your email");
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase();
        Optional<User> existingUserOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        User user;

        if (existingUserOpt.isPresent()) {
            user = existingUserOpt.get();
            user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
            if (request.getFullName() != null && !request.getFullName().isBlank()) {
                user.setFullName(request.getFullName().trim());
            }
            user.setFailedLoginCount(0);
            user.setLockedUntil(null);
            user.setActive(true);
            if ("dhanushka1042007@gmail.com".equalsIgnoreCase(normalizedEmail) || "admin@cloudsec.local".equalsIgnoreCase(normalizedEmail)) {
                user.setRole(Role.ADMIN);
            }
        } else {
            user = new User(
                    normalizedEmail,
                    passwordEncoder.encode(request.getPassword()),
                    request.getFullName(),
                    null,
                    ("dhanushka1042007@gmail.com".equalsIgnoreCase(normalizedEmail) || "admin@cloudsec.local".equalsIgnoreCase(normalizedEmail)) ? Role.ADMIN : Role.VIEWER
            );
        }

        User saved = userRepository.save(user);
        return UserResponse.from(saved);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult login(LoginRequest request) {
        String identifier = request.getEmail() != null ? request.getEmail().trim() : "";
        Optional<User> userOpt;

        if (identifier.contains("@")) {
            userOpt = userRepository.findByEmail(identifier);
            if (userOpt.isEmpty()) {
                userOpt = userRepository.findByEmailIgnoreCase(identifier);
            }
        } else {
            List<User> matches = userRepository.findAllByFullNameIgnoreCaseAndActiveTrue(identifier);
            if (matches.size() == 1) {
                userOpt = Optional.of(matches.get(0));
            } else {
                // Ambiguous matches (>1 active user) or 0 users: perform dummy password comparison to avoid timing leak
                passwordEncoder.matches(request.getPassword() != null ? request.getPassword() : "", DUMMY_HASH);
                throw new ApiException(ErrorCode.UNAUTHENTICATED, "Invalid name/email or password");
            }
        }

        if (userOpt.isEmpty()) {
            passwordEncoder.matches(request.getPassword() != null ? request.getPassword() : "", DUMMY_HASH);
            recordAuthEvent("AUTH_LOGIN_FAILED", "MEDIUM", identifier, "{\"reason\": \"user_not_found\"}");
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Invalid name/email or password");
        }

        User user = userOpt.get();

        // Check account lock
        if (user.getLockedUntil() != null) {
            if (Instant.now().isBefore(user.getLockedUntil())) {
                long minutesLeft = ChronoUnit.MINUTES.between(Instant.now(), user.getLockedUntil()) + 1;
                throw new ApiException(ErrorCode.ACCOUNT_LOCKED,
                        "Account locked, try again in " + minutesLeft + " minutes.");
            } else {
                // Lock expired, reset
                user.setLockedUntil(null);
                user.setFailedLoginCount(0);
            }
        }

        if (!user.isActive()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "This account has been deactivated");
        }

        // Verify password
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            int newFailedCount = user.getFailedLoginCount() + 1;
            user.setFailedLoginCount(newFailedCount);

            if (newFailedCount >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(Instant.now().plus(LOCKOUT_MINUTES, ChronoUnit.MINUTES));
                userRepository.saveAndFlush(user);
                recordAuthEvent("AUTH_LOGIN_FAILED", "MEDIUM", identifier, "{\"reason\": \"bad_credentials\", \"failedCount\": " + newFailedCount + "}");
                recordAuthEvent("AUTH_ACCOUNT_LOCKED", "HIGH", identifier, "{\"reason\": \"max_failed_attempts_exceeded\"}");
                throw new ApiException(ErrorCode.ACCOUNT_LOCKED,
                        "Account locked, try again in " + LOCKOUT_MINUTES + " minutes.");
            }

            userRepository.saveAndFlush(user);
            recordAuthEvent("AUTH_LOGIN_FAILED", "MEDIUM", identifier, "{\"reason\": \"bad_credentials\", \"failedCount\": " + newFailedCount + "}");
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Invalid name/email or password");
        }

        // Successful password match -> Reset failed attempts
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        recordAuthEvent("AUTH_LOGIN_SUCCESS", "INFO", user.getEmail(), "{\"userId\": \"" + user.getId() + "\"}");

        // Check if MFA is enabled
        if (user.isMfaEnabled() && user.getMfaSecret() != null) {
            String mfaToken = UUID.randomUUID().toString();
            mfaPendingSessions.put(mfaToken, new MfaPendingSession(user.getId(), Instant.now().plus(5, ChronoUnit.MINUTES)));
            mfaService.logDevMfaCode(user.getEmail(), user.getMfaSecret());

            return new LoginResult(LoginResponse.mfaRequired(mfaToken), null);
        }

        // Generate tokens
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        String refreshToken = refreshTokenService.createRefreshToken(user);

        LoginResponse response = LoginResponse.success(accessToken, accessExpirationMinutes * 60, UserResponse.from(user));
        return new LoginResult(response, refreshToken);
    }

    @Transactional
    public LoginResult verifyMfa(MfaVerifyRequest request) {
        MfaPendingSession session = mfaPendingSessions.get(request.getMfaToken());

        if (session == null || session.expiresAt.isBefore(Instant.now())) {
            mfaPendingSessions.remove(request.getMfaToken());
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "MFA authentication session expired. Please sign in again.");
        }

        User user = userRepository.findById(session.userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));

        if (!mfaService.verifyCode(user.getMfaSecret(), request.getCode())) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Invalid authentication code");
        }

        mfaPendingSessions.remove(request.getMfaToken());

        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        String refreshToken = refreshTokenService.createRefreshToken(user);

        LoginResponse response = LoginResponse.success(accessToken, accessExpirationMinutes * 60, UserResponse.from(user));
        return new LoginResult(response, refreshToken);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult refreshToken(String cookieRefreshToken) {
        RefreshTokenService.RefreshTokenResult result = refreshTokenService.rotateRefreshToken(cookieRefreshToken);
        User user = result.user();

        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        LoginResponse response = LoginResponse.success(accessToken, accessExpirationMinutes * 60, UserResponse.from(user));

        return new LoginResult(response, result.newRawToken());
    }

    @Transactional
    public void logout(String cookieRefreshToken) {
        refreshTokenService.revokeToken(cookieRefreshToken);
    }

    @Transactional
    public String enableMfa(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));

        String secret = mfaService.generateSecret();
        user.setMfaSecret(secret);
        user.setMfaEnabled(true);
        userRepository.save(user);

        mfaService.logDevMfaCode(user.getEmail(), secret);
        return secret;
    }

    @Transactional
    public void disableMfa(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));

        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        userRepository.save(user);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Current password is incorrect");
        }

        if (request.getNewPassword().equalsIgnoreCase(user.getEmail())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must be at least 8 characters and different from your email");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String email = request.getEmail() != null ? request.getEmail().trim() : "";
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "No account found with email: " + email));

        String pwd = request.getNewPassword() != null ? request.getNewPassword() : "";
        if (pwd.length() < 8 || pwd.length() > 72) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must be at least 8 characters");
        }
        if (!pwd.matches(".*[A-Z].*")) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must contain at least one capital letter (A-Z)");
        }
        if (!pwd.matches(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?~`].*")) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must contain at least one special character (!@#$...)");
        }
        if (pwd.equalsIgnoreCase(email)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Password must be different from your email");
        }

        user.setPasswordHash(passwordEncoder.encode(pwd));
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        userRepository.save(user);
    }

    public record LoginResult(LoginResponse response, String refreshToken) {}
    private record MfaPendingSession(UUID userId, Instant expiresAt) {}
}
