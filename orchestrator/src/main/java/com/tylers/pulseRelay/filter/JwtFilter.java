package com.tylers.pulseRelay.filter;

import com.tylers.pulseRelay.dto.CustomUserDetailsService;
import com.tylers.pulseRelay.dto.UserPrincipal;
import com.tylers.pulseRelay.utils.JwtHelper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private final CustomUserDetailsService userDetailsService;
    private final JwtHelper jwtHelper;
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,@NonNull FilterChain filterChain) throws ServletException, IOException {

        try {
            String token = extractToken(request);

            if(token != null) {

                long userId = jwtHelper.extractUserId(token);
                String publicID = jwtHelper.extractPublicId(token);

                if(userId != 0L && SecurityContextHolder.getContext().getAuthentication() == null) {
                    UserDetails userDetails = userDetailsService.loadUserByUserId(userId);

                    UserPrincipal principal = new UserPrincipal(userId,UUID.fromString(publicID),userDetails.getUsername(),userDetails.getPassword(),userDetails.getAuthorities());

                    if(jwtHelper.validateToken(token,userDetails)) {
                        UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(principal,null,principal.getAuthorities());
                        authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authenticationToken);

                    }
                }
            }
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request,response);
    }

    private String extractToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if(StringUtils.hasText(bearerToken) &&
                bearerToken.startsWith("Bearer ") &&
                !bearerToken.equals("Bearer null")){
            return bearerToken.substring(7);
        }

        return null;
    }
}
