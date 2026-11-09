package com.Lumina.configuration;

import java.util.Arrays;
import java.util.Collections;

import com.Lumina.service.OAuth2SuccessHandler;
import com.Lumina.service.OAuth2UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;


@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig{

    @org.springframework.beans.factory.annotation.Value("${app.cors.allowed-origins:http://localhost:3000,http://127.0.0.1:3000,http://localhost:3200,http://127.0.0.1:3200,http://localhost:3201,http://127.0.0.1:3201}")
    private String allowedOrigins;

    @Autowired
    private AuthenticationProvider authProvider;

    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Autowired
    OAuth2UserService  oAuth2UserService;

    @Autowired
    OAuth2SuccessHandler  oAuth2SuccessHandler;

    @Bean
    public SecurityFilterChain doSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .formLogin(formLogin -> formLogin.disable())
                .httpBasic(httpBasicAuth -> httpBasicAuth.disable())
                .oauth2Login(oauth -> oauth
                        .userInfoEndpoint(userInfo -> userInfo
                                .userService(oAuth2UserService)
                        )
                        .successHandler(oAuth2SuccessHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/courses/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/courses/mentor/**").hasRole("MENTOR")
                        .requestMatchers(HttpMethod.GET, "/api/v1/courses/**", "/api/v1/categories/**", "/api/v1/tags/**").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/api/v1/videos/**").permitAll()
                        .requestMatchers("/api/v1/book/new-arrivals/**").permitAll()
                        .requestMatchers("/api/v1/book/top-rated/**").permitAll()
                        .requestMatchers("/api/v1/book/best-selling/**").permitAll()
                        .requestMatchers("/api/v1/user/updatePasswordLogin/**").permitAll()
                        .requestMatchers("/api/v1/book/**").permitAll()

                        .requestMatchers("/api/v1/order/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/review/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/address/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/cart/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/user/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/customer/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/category/**").hasAnyRole("USER", "ADMIN")
                        .requestMatchers("/api/v1/bookorder/**").hasAnyRole("USER", "ADMIN")

                        .anyRequest().authenticated()
                )

                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

                .authenticationProvider(authProvider)

                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);


        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(origin -> !origin.isEmpty()).toList());
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

}
