package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.*;
import com.tylers.pulseRelay.exception.*;
import com.tylers.pulseRelay.mapper.UserMapper;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.repository.UserRepository;
import com.tylers.pulseRelay.utils.JwtHelper;
import com.tylers.pulseRelay.utils.TokenSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final JwtHelper helper;
    private final StringRedisTemplate redisTemplate;
    private final TokenSessionService tokenSessionService;
    private final EmailService emailService;
    private final UserMapper userMapper;
    private final BCryptPasswordEncoder passwordEncoder;

    private static final String VERIFY_PREFIX = "auth:verify:";
    private static final Duration VERIFY_TTL = Duration.ofMinutes(15);
    private static final String VERIFY_COOLDOWN_PREFIX = "auth:verify:cooldown:";
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);

    public void register(RegisterRequest request) {

        if(!emailService.hasMXRecord(request.email())) {
            throw new InvalidEmailException("Invalid Email Domain");
        }
        if(userRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException("Account already in use.");
        }

        User user = userMapper.toUser(request);

        user.setPassword(passwordEncoder.encode(user.getPassword()));

        String verificationToken = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(VERIFY_PREFIX,verificationToken,VERIFY_TTL);

        String key = VERIFY_PREFIX + verificationToken;

        emailService.sendEmail(new EmailRequest(user.getEmail(),user.getFullName(),verificationToken));

        User savedUser = userRepository.save(user);

        redisTemplate.opsForValue().set(key,String.valueOf(savedUser.getId()));
    }

    public AuthTokenResponse login(LoginRequest request) {

        if(!emailService.hasMXRecord(request.email())) {
           throw new InvalidEmailException("Email domain doesn't exist");
        }
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new AuthorizationException("Invalid credentials"));


        if(!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new AuthorizationException("Invalid credentials");
        }

        if(!user.isEnabled()) {
            throw new AccountDisabledException("Account is not enabled");
        }

        String familyId = UUID.randomUUID().toString();
        String refreshToken = tokenSessionService.createTokenFamily(user.getId(),familyId);
        String accessToken = helper.generateToken(user,Duration.ofMinutes(15));

        return AuthTokenResponse.builder()
                .refreshToken(refreshToken)
                .familyId(familyId)
                .accessToken(accessToken)
                .build();
    }

    public AuthTokenResponse refreshToken(RefreshTokenRequest request) {

        String[] parts = request.token().split("\\.",-1);


        if(parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()){
            throw new MalformedTokenException("Malformed token");
        }

        long userId;

        try{
            userId = Long.parseLong(parts[0]);
        } catch(NumberFormatException e){
            throw new IllegalArgumentException("Malformed UserID");
        }

        var familyId = parts[1];
        var secret = parts[2];

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthorizationException("Invalid credentials"));

        var newSecret = tokenSessionService.rotateToken(userId, familyId, secret);

        var newFreshToken = userId + "." + familyId + "." + newSecret;

        var newAccessToken = helper.generateToken(user, Duration.ofMinutes(15));

        return AuthTokenResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newFreshToken)
                .familyId(familyId)
                .build();
    }

    public void logout(long userId,String familyToken) {
        if(userId == 0L || familyToken == null || familyToken.isBlank()) return;
        tokenSessionService.revokeSession(userId,familyToken);
    }

    @Transactional
    public AuthTokenResponse verify(String token) throws ResourceNotFoundException {

        if(token == null || token.isBlank()) {
            throw new MalformedTokenException("Missing verification token");
        }

        String key = VERIFY_PREFIX + token;

        String rawUserId = redisTemplate.opsForValue().getAndDelete(key);

        if(rawUserId == null) {
            throw new AuthorizationException("Verification link is invalid or has expired");
        }
        User user = userRepository.findById(Long.parseLong(rawUserId))
                        .orElseThrow(() -> new ResourceNotFoundException("User not found"));


        user.setEnabled(true);
        userRepository.save(user);

        String familyId = UUID.randomUUID().toString();
        String refreshToken = tokenSessionService.createTokenFamily(user.getId(),familyId);
        String accessToken = helper.generateToken(user,Duration.ofMinutes(15));

        return AuthTokenResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .familyId(familyId)
                .build();
    }

    public void resendVerification(String email) {
        String normalizedEmail = email.trim();
        String cooldownKey = VERIFY_COOLDOWN_PREFIX + normalizedEmail;

        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(cooldownKey,"1",RESEND_COOLDOWN);

        if(Boolean.FALSE.equals(acquired)) {
            throw new IllegalStateException("Please wait 60 seconds before requesting another email.");
        }

        userRepository.findByEmail(normalizedEmail).ifPresent(user -> {
            if (user.isEnabled()) {
                return; // Already verified; no need to resend
            }

            String newToken = UUID.randomUUID().toString();
            redisTemplate.opsForValue().set(
                    VERIFY_PREFIX + newToken,
                    String.valueOf(user.getId()),
                    VERIFY_TTL
            );

            emailService.sendEmail(new EmailRequest(user.getEmail(), user.getFullName(), newToken));
        });
    }
}
