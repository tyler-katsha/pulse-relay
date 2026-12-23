package com.tylers.pulseRelay.dto;

import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.models.User;
import com.tylers.pulseRelay.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;


    @Override
    public UserDetails loadUserByUsername(@NonNull String username) throws UsernameNotFoundException {
        Optional<User> user;
        try {
            user = Optional.of(userRepository.findByEmail(username)
                    .orElseThrow(() -> new ResourceNotFoundException("Email doesn't exist")));
        } catch (ResourceNotFoundException e) {
            throw new RuntimeException(e);
        }

        return UserPrincipal.builder()
                .username(user.get().getEmail())
                .password(user.get().getPassword())
                .build();
    }

    public UserDetails loadUserByUserId(@NonNull long userId) throws UsernameNotFoundException {
        Optional<User> user;
        try {
            user = Optional.of(userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("ID doesn't exist")));
        } catch (ResourceNotFoundException e) {
            throw new RuntimeException(e);
        }

        return UserPrincipal.builder()
                .username(user.get().getEmail())
                .password(user.get().getPassword())
                .build();
    }
}
