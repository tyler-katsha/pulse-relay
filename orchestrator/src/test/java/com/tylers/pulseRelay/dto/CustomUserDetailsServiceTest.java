package com.tylers.pulseRelay.dto;

import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Custom User Details Service Testing")
class CustomUserDetailsServiceTest {

    private final UserDetails userDetails = UserPrincipal.builder()
            .username("test123@gmail.com")
            .password("johnDoe")
            .build();

    private final User user = User.builder().email("test123@gmail.com")
            .password("johnDoe")
            .build();
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomUserDetailsService customUserDetailsService;

    @DisplayName("Load user by Email or Username successfully")
    @Test
    void loadUserByEmailOrUsernameSuccessfully(){
        when(userRepository.findByEmail(userDetails.getUsername()))
                .thenReturn(Optional.of(user));

        UserDetails userDetails1 = customUserDetailsService.loadUserByUsername(userDetails.getUsername());

        verify(userRepository,times(1))
                .findByEmail(userDetails.getUsername());

        assertEquals(userDetails.getUsername(),userDetails1.getUsername());
        assertEquals(userDetails.getPassword(),userDetails1.getPassword());

    }

    @DisplayName("Load user by Email or Username throws RNF")
    @Test
    void loadUserByEmailOrUsernameThrowsRNF() {
        when(userRepository.findByEmail(userDetails.getUsername()))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> customUserDetailsService.loadUserByUsername(userDetails.getUsername()));

        verify(userRepository, times(1))
                .findByEmail(userDetails.getUsername());

    }

    @DisplayName("Load user by UserID successfully")
    @Test
    void loadUserByUserIDSuccessfully(){
        when(userRepository.findById(100L))
                .thenReturn(Optional.of(user));

        UserDetails userDetails1 = customUserDetailsService.loadUserByUserId(100L);

        verify(userRepository,times(1))
                .findById(100L);

        assertEquals(userDetails.getUsername(),userDetails1.getUsername());
        assertEquals(userDetails.getPassword(),userDetails1.getPassword());
    }

    @DisplayName("Load user by UserID throws RNF")
    @Test
    void loadUserByUserIDThrowsRNF(){
        when(userRepository.findById(100L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> customUserDetailsService.loadUserByUserId(100L));

        verify(userRepository, times(1))
                .findById(100L);
    }
}