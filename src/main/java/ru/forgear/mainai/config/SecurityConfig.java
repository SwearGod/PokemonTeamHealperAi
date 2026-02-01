package ru.forgear.mainai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(authorize -> authorize
                // Public UI pages
                .requestMatchers("/", "/pokemon", "/pokemon/**", "/sync", "/sync/**").permitAll()
                .requestMatchers("/public/**").permitAll()
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                // Pokemon API endpoints - public for reading
                .requestMatchers(HttpMethod.GET, "/api/v1/pokemon/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/pokemon/sync").permitAll()
                // Public team endpoints
                .requestMatchers(HttpMethod.GET, "/api/v1/teams/public/**").permitAll()
                // Recommend starters is public
                .requestMatchers(HttpMethod.GET, "/api/v1/recommend/starters").permitAll()
                // Build core by name is public
                .requestMatchers(HttpMethod.POST, "/api/v1/recommend/core/byName").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/recommend/core/**").permitAll()
                // All other API endpoints require authentication
                .requestMatchers("/api/v1/**").authenticated()
                // All other pages require authentication
                .anyRequest().authenticated()
            )
            .oauth2Login(oauth2 -> oauth2
                .defaultSuccessUrl("/", true)
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/")
                .permitAll()
            )
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/api/v1/**") // Disable CSRF for API endpoints
            );

        return http.build();
    }
}
