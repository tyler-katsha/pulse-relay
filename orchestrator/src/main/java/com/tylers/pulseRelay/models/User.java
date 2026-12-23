package com.tylers.pulseRelay.models;

import com.tylers.pulseRelay.enums.Role;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Entity
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name= "id")
    private long id;

    @UuidGenerator
    @Column(name= "public_id",nullable = false,updatable = false,unique = true)
    private UUID publicId;

    @Column(name = "email",nullable = false)
    private String email;
    @Column(name = "password",nullable = false)
    private String password;
    @Column(name = "full_name",nullable = false)
    private String fullName;
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "role",nullable = false)
    private Role role = Role.USER;
    @Builder.Default
    @Column(name = "enabled",nullable = false)
    private boolean enabled = false;

    @CreationTimestamp
    @Column(name = "created_at",nullable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at",nullable = false)
    private Instant updatedAt;


    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }
}
