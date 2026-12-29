package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.*;
import com.tylers.pulseRelay.enums.Role;
import com.tylers.pulseRelay.exception.*;
import com.tylers.pulseRelay.mapper.UserMapper;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.repository.UserRepository;
import com.tylers.pulseRelay.utils.JwtHelper;
import com.tylers.pulseRelay.utils.TokenSessionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("User Service Testing")
class UserServiceTest {


    private final String VERIFY_PREFIX = "auth:verify:";
    private final Duration VERIFY_TTL = Duration.ofMinutes(15);
    private final String VERIFY_COOLDOWN_PREFIX = "auth:verify:cooldown:";
    private final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private final String familyID = UUID.randomUUID().toString();
    private final String refreshToken = UUID.randomUUID().toString();
    private final String accessToken = UUID.randomUUID().toString();
    private final String verificationToken = UUID.randomUUID().toString();

    private final RegisterRequest registerRequest = new RegisterRequest("james@gmail.com","password123","James Bond");
    private final LoginRequest loginRequest = new LoginRequest(registerRequest.email(),registerRequest.password());



    @Spy
    private UserMapper userMapper = Mappers.getMapper(UserMapper.class);
    @Spy
    private BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);
    @Captor
    private ArgumentCaptor<User> captor;

    @Mock
    private UserRepository userRepository;
    @Mock
    private JwtHelper helper;

    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private TokenSessionService tokenSessionService;
    @Mock
    private EmailService emailService;


    @InjectMocks
    private UserService userService;

    @DisplayName("Register Successfully")
    @Test
    void registerSuccessfully(){

        when(emailService.hasMXRecord(registerRequest.email()))
                .thenReturn(true);
        when(userRepository.existsByEmail(registerRequest.email()))
                .thenReturn(false);

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        userService.register(registerRequest);

        ArgumentCaptor<EmailRequest> emailCaptor = ArgumentCaptor.forClass(EmailRequest.class);

        verify(emailService,times(1))
                .hasMXRecord(eq(registerRequest.email()));
        verify(userRepository,times(1))
                .existsByEmail(registerRequest.email());
        verify(userMapper,times(1))
                .toUser(registerRequest);
        verify(valueOperations,times(1))
                .set(startsWith(VERIFY_PREFIX),anyString(),eq(VERIFY_TTL));
        verify(emailService,times(1))
                .sendEmail(emailCaptor.capture());
        verify(userRepository,times(1))
                .save(captor.capture());
        verify(valueOperations,times(1))
                .set(anyString(),anyString());

        User saved = captor.getValue();

        assertEquals(registerRequest.email(),saved.getEmail());
        assertTrue(passwordEncoder.matches(registerRequest.password(),saved.getPassword()));
        assertEquals(Role.USER,saved.getRole());
        assertEquals(registerRequest.fullName(),saved.getFullName());
        assertFalse(saved.isEnabled());

        EmailRequest emailSaved = emailCaptor.getValue();
        assertEquals(registerRequest.email(),emailSaved.email());
        assertEquals(registerRequest.fullName(),emailSaved.fullName());
        assertNotNull(emailSaved.token());

    }

    @DisplayName("Register Invalid Email")
    @Test
    void registerInvalidEmail(){
        RegisterRequest req =
                new RegisterRequest(
                        "fake@gmail.com",
                        "1",
                        UUID.randomUUID().toString()
                );

        when(emailService.hasMXRecord(req.email()))
                .thenReturn(false);

        assertThrows(InvalidEmailException.class,() -> userService.register(req));

        verify(emailService,times(1))
                .hasMXRecord(eq(req.email()));

        verifyNoMoreInteractions(emailService);

        verifyNoInteractions(userMapper);
        verifyNoInteractions(redisTemplate);
        verifyNoInteractions(passwordEncoder);
        verifyNoInteractions(userRepository);

    }

    @DisplayName("Register Email Already Exist")
    @Test
    void registerEmailAlreadyExist(){

        when(emailService.hasMXRecord(registerRequest.email()))
                .thenReturn(true);

        when(userRepository.existsByEmail(registerRequest.email()))
                .thenReturn(true);

        assertThrows(IllegalArgumentException.class,() -> userService.register(registerRequest));

        verify(emailService,times(1))
                .hasMXRecord(eq(registerRequest.email()));
        verify(userRepository,times(1))
                .existsByEmail(eq(registerRequest.email()));

        verifyNoMoreInteractions(userRepository,emailService);

        verifyNoInteractions(userMapper,redisTemplate);
    }

    @DisplayName("Login Successfully")
    @Test
    void loginSuccessfully(){

        User existingUser = User.builder()
                .id(1L)
                .email("james.bond@gmail.com")
                .password(passwordEncoder.encode("password123"))
                .enabled(true)
                .build();

        when(emailService.hasMXRecord(loginRequest.email()))
                .thenReturn(true);

        when(userRepository.findByEmail(loginRequest.email()))
                .thenReturn(Optional.of(existingUser));
        when(tokenSessionService.createTokenFamily(eq(existingUser.getId()),anyString()))
                .thenReturn(refreshToken);
        when(helper.generateToken(existingUser,Duration.ofMinutes(15)))
                .thenReturn(accessToken);

        AuthTokenResponse response = userService.login(loginRequest);

        ArgumentCaptor<String> familyIDCaptor = ArgumentCaptor.captor();

        verify(emailService,times(1))
                .hasMXRecord(loginRequest.email());
        verify(userRepository,times(1))
                .findByEmail(loginRequest.email());
        verify(passwordEncoder,times(1))
                .matches(loginRequest.password(),existingUser.getPassword());
        verify(tokenSessionService,times(1))
                .createTokenFamily(eq(existingUser.getId()),familyIDCaptor.capture());
        verify(helper,times(1))
                .generateToken(existingUser,Duration.ofMinutes(15));

        assertEquals(accessToken,response.accessToken());
        assertNotNull(response.familyId());
        assertEquals(refreshToken,response.refreshToken());
        assertEquals(familyIDCaptor.getValue(),response.familyId());

    }

    @DisplayName("Login Incorrect Email throws AE")
    @Test
    void loginIncorrectEmail(){
        LoginRequest badLoginRequest = new LoginRequest("james.bond1@gmail.com", "password123");
        when(emailService.hasMXRecord(badLoginRequest.email()))
                .thenReturn(true);

        when(userRepository.findByEmail(badLoginRequest.email()))
                .thenReturn(Optional.empty());

        assertThrows(AuthorizationException.class,() -> userService.login(badLoginRequest));

        verify(emailService,times(1))
                .hasMXRecord(badLoginRequest.email());
        verify(userRepository,times(1))
                .findByEmail(badLoginRequest.email());

        verifyNoMoreInteractions(emailService,userRepository);
        verifyNoInteractions(tokenSessionService,helper);
    }

    @DisplayName("Login Incorrect Password throws AE")
    @Test
    void loginPasswordIsIncorrect(){
        LoginRequest badLoginRequest = new LoginRequest("james.bond@gmail.com", "wrong_password");
        User existingUser = User.builder()
                .id(1L)
                .email("james.bond@gmail.com")
                .password(passwordEncoder.encode("password123"))
                .enabled(true)
                .build();

        when(emailService.hasMXRecord(badLoginRequest.email()))
                .thenReturn(true);

        when(userRepository.findByEmail(badLoginRequest.email()))
                .thenReturn(Optional.of(existingUser));

        assertThrows(AuthorizationException.class,() -> userService.login(badLoginRequest));

        verify(emailService,times(1))
                .hasMXRecord(badLoginRequest.email());
        verify(userRepository,times(1))
                .findByEmail(badLoginRequest.email());
        verify(passwordEncoder,times(1))
                .matches(badLoginRequest.password(),existingUser.getPassword());

        verifyNoMoreInteractions(emailService,userRepository);
        verifyNoInteractions(tokenSessionService,helper);
    }
    @DisplayName("Login Account Disabled throws ADE")
    @Test
    void loginAccountIsDisabled(){
        User existingUser = User.builder()
                .id(1L)
                .email("james.bond@gmail.com")
                .password(passwordEncoder.encode("password123"))
                .enabled(false)
                .build();

        when(emailService.hasMXRecord(loginRequest.email()))
                .thenReturn(true);
        when(userRepository.findByEmail(loginRequest.email()))
                .thenReturn(Optional.of(existingUser));

        assertThrows(AccountDisabledException.class,() -> userService.login(loginRequest));

        verify(emailService,times(1))
                .hasMXRecord(loginRequest.email());
        verify(userRepository,times(1))
                .findByEmail(loginRequest.email());
        verify(passwordEncoder,times(1))
                .matches(loginRequest.password(),existingUser.getPassword());

        verifyNoMoreInteractions(emailService,userRepository);
        verifyNoInteractions(tokenSessionService,helper);

    }

    @DisplayName("Login Email doesnt exist")
    @Test
    void loginEmailDoesntExist(){

        when(emailService.hasMXRecord(loginRequest.email()))
                .thenReturn(true);

        when(userRepository.findByEmail(loginRequest.email()))
                .thenReturn(Optional.empty());

        assertThrows(AuthorizationException.class,() -> userService.login(loginRequest));

        verify(emailService,times(1))
                .hasMXRecord(loginRequest.email());
        verify(userRepository,times(1))
                .findByEmail(loginRequest.email());

        verifyNoMoreInteractions(emailService,userRepository);
        verifyNoInteractions(tokenSessionService,helper);
    }


    @DisplayName("Refresh Token Successfully")
    @Test
    void refreshTokenSuccessfully(){

        User existingUser = User.builder()
                .id(1L)
                .email("james.bond@gmail.com")
                .password(passwordEncoder.encode("password123"))
                .enabled(false)
                .build();

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(existingUser));
        when(tokenSessionService.rotateToken(anyLong(),anyString(),anyString()))
                .thenReturn(refreshToken);
        when(helper.generateToken(existingUser,Duration.ofMinutes(15)))
                .thenReturn(accessToken);

        AuthTokenResponse response = userService.refreshToken(new RefreshTokenRequest("1.familyID.ogToken"));

        verify(userRepository,times(1))
                .findById(eq(existingUser.getId()));
        verify(tokenSessionService,times(1))
                .rotateToken(eq(existingUser.getId()),anyString(),anyString());
        verify(helper,times(1))
                .generateToken(existingUser,Duration.ofMinutes(15));


        assertEquals("1.familyID."+refreshToken,response.refreshToken());
        assertEquals(accessToken,response.accessToken());
        assertEquals("familyID",response.familyId());

    }

    @DisplayName("Refresh Token Malformed Token throws MTE")
    @Test
    void refreshTokenMalformedToken(){

        assertThrows(MalformedTokenException.class,
                () -> userService.refreshToken(new RefreshTokenRequest("malformedToken")));

        verifyNoInteractions(userRepository,tokenSessionService,helper);
    }

    @DisplayName("Refresh Token Malformed UserID throws IAE")
    @Test
    void refreshTokenMalformedUserID(){
        assertThrows(IllegalArgumentException.class,
                () -> userService.refreshToken(new RefreshTokenRequest("1$.familyID.secretID")));

        verifyNoInteractions(userRepository,tokenSessionService,helper);
    }

    @DisplayName("Refresh Token User doesnt exist throws AE")
    @Test
    void refreshTokenUserDoesntExist(){

        when(userRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(AuthorizationException.class,
                () -> userService.refreshToken(new RefreshTokenRequest("1.familyID.secretID")));

        verifyNoMoreInteractions(userRepository);
        verifyNoInteractions(tokenSessionService,helper);
    }


    @DisplayName("Logout Successfully")
    @Test
    void logoutSuccessfully(){

        userService.logout(1L,"familyID");

        verify(tokenSessionService,times(1))
                .revokeSession(eq(1L),anyString());


    }
    @DisplayName("Logout Zero Interactions With Token Session Service Unable To Revoke Token")
    @Test
    void logoutZeroInteractionsWithTokenSessionServiceUnableToRevokeToken(){
        userService.logout(1L,null);
        verifyNoInteractions(tokenSessionService);
    }

    @DisplayName("Logout UserID Is invalid")
    @Test
    void logoutUserIDIsInvalid(){
        userService.logout(0,"familyID");
        verifyNoInteractions(tokenSessionService);
    }

    @DisplayName("Logout Family Token Is Blank")
    @Test
    void logoutFamilyTokenIsBlank(){
        userService.logout(1L,"");
        verifyNoInteractions(tokenSessionService);
    }

    @DisplayName("Verify Successfully")
    @Test
    void verifySuccessfully(){
        String key = VERIFY_PREFIX + verificationToken;

        User existingUser = User.builder()
                .id(1L)
                .email("james.bond@gmail.com")
                .password(passwordEncoder.encode("password123"))
                .enabled(true)
                .build();

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(valueOperations.getAndDelete(key))
                .thenReturn(String.valueOf(Long.valueOf(1L)));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(existingUser));
        when(tokenSessionService.createTokenFamily(eq(1L),anyString()))
                .thenReturn(refreshToken);
        when(helper.generateToken(existingUser,Duration.ofMinutes(15)))
                .thenReturn(accessToken);

        AuthTokenResponse tokenResponse = userService.verify(verificationToken);


        ArgumentCaptor<String> familyIDCaptor = ArgumentCaptor.captor();
        verify(valueOperations,times(1)).getAndDelete(eq(key));
        verify(userRepository,times(1))
                .findById(eq(1L));
        verify(userRepository,times(1))
                .save(captor.capture());
        verify(tokenSessionService,times(1))
                .createTokenFamily(eq(1L),familyIDCaptor.capture());

        User saved = captor.getValue();

        assertTrue(saved.isEnabled());
        assertNotNull(familyIDCaptor.getValue());
        assertEquals(familyIDCaptor.getValue(),tokenResponse.familyId());
        assertEquals(accessToken,tokenResponse.accessToken());
        assertEquals(refreshToken,tokenResponse.refreshToken());
    }

    @DisplayName("Verify Malformed Token throws MTE")
    @Test
    void verifyMalformedToken(){

        assertThrows(MalformedTokenException.class,() -> userService.verify(null));

        verifyNoInteractions(
                redisTemplate,
                valueOperations,
                userRepository,
                tokenSessionService,
                helper);
    }

    @DisplayName("Verify Verification Link is Expired")
    @Test
    void verifyVerificationLinkIsExpired(){
        String key = VERIFY_PREFIX + verificationToken;


        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(valueOperations.getAndDelete(key))
                .thenReturn(null);

        assertThrows(AuthorizationException.class,() -> userService.verify(verificationToken));


        verify(valueOperations,times(1)).getAndDelete(eq(key));

        verifyNoMoreInteractions(redisTemplate,valueOperations);
        verifyNoInteractions(userRepository,tokenSessionService,helper);
    }

    @DisplayName("Verify Throws RNF")
    @Test
    void verifyThrowsRNF(){
        String key = VERIFY_PREFIX + verificationToken;

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(valueOperations.getAndDelete(key))
                .thenReturn(String.valueOf(Long.valueOf(1L)));
        when(userRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,() -> userService.verify(verificationToken));


        verify(valueOperations,times(1)).getAndDelete(eq(key));
        verify(userRepository,times(1))
                .findById(eq(1L));

        verifyNoMoreInteractions(redisTemplate,valueOperations,userRepository);
        verifyNoInteractions(tokenSessionService,helper);

    }

    @DisplayName("Resend Verification Successfully")
    @Test
    void resendVerificationSuccessfully(){

        String email = "johnDoe@gmail.com";
        String key = VERIFY_COOLDOWN_PREFIX + email.trim();

        User existingUser = User.builder()
                .id(1L)
                .email(email)
                .enabled(false)
                .build();

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq(key),eq("1"),eq(RESEND_COOLDOWN)))
                .thenReturn(true);
        when(userRepository.findByEmail(email))
                .thenReturn(Optional.of(existingUser));


        userService.resendVerification(email);

        ArgumentCaptor<String> tokenCaptor = ArgumentCaptor.captor();
        ArgumentCaptor<EmailRequest> emailCaptor = ArgumentCaptor.captor();
        verify(valueOperations,times(1))
                .setIfAbsent(key,"1",RESEND_COOLDOWN);
        verify(userRepository,times(1))
                .findByEmail(email);
        verify(valueOperations,times(1))
                .set(tokenCaptor.capture(),eq(String.valueOf(existingUser.getId())),eq(VERIFY_TTL));
        verify(emailService,times(1))
                .sendEmail(emailCaptor.capture());

        EmailRequest sentEmail = emailCaptor.getValue();
        assertEquals(email, sentEmail.email());
        assertEquals(existingUser.getFullName(), sentEmail.fullName());
        assertNotNull(sentEmail.token());
        assertEquals(VERIFY_PREFIX + sentEmail.token(), tokenCaptor.getValue());
    }

    @DisplayName("Resend Verification throws ISE")
    @Test
    void resendVerificationISE(){
        String email = "johnDoe@gmail.com";
        String key = VERIFY_COOLDOWN_PREFIX + email.trim();


        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq(key),eq("1"),eq(RESEND_COOLDOWN)))
                .thenReturn(false);


        assertThrows(IllegalStateException.class,
                () -> userService.resendVerification(email));

        verify(valueOperations,times(1))
                .setIfAbsent(key,"1",RESEND_COOLDOWN);


        verifyNoMoreInteractions(redisTemplate,valueOperations);
        verifyNoInteractions(userRepository,emailService);


    }
    @DisplayName("Resend Verification Account Already Enabled")
    @Test
    void resendVerificationAccountAlreadyEnabled(){
        String email = "johnDoe@gmail.com";
        String key = VERIFY_COOLDOWN_PREFIX + email.trim();

        User existingUser = User.builder()
                .id(1L)
                .email(email)
                .enabled(true)
                .build();

        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq(key),eq("1"),eq(RESEND_COOLDOWN)))
                .thenReturn(true);
        when(userRepository.findByEmail(email))
                .thenReturn(Optional.of(existingUser));


        userService.resendVerification(email);

        verify(valueOperations,times(1))
                .setIfAbsent(key,"1",RESEND_COOLDOWN);
        verify(userRepository,times(1))
                .findByEmail(email);

        verifyNoMoreInteractions(redisTemplate,valueOperations,userRepository);
        verifyNoInteractions(emailService);
    }

}