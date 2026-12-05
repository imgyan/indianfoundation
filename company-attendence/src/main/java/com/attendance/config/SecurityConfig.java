package com.attendance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import com.attendance.security.CustomUserDetailsService;

@Configuration
public class SecurityConfig {

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public DaoAuthenticationProvider authenticationProvider(CustomUserDetailsService userDetailsService,
			PasswordEncoder passwordEncoder) {

		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
		provider.setPasswordEncoder(passwordEncoder());

		return provider;
	}

	@Bean
	public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {

		return configuration.getAuthenticationManager();
	}

	@Bean
	public SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, DaoAuthenticationProvider authenticationProvider,
			SecurityContextRepository securityContextRepository) throws Exception {

		http.authenticationProvider(authenticationProvider)

				.csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
						.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))

				.securityContext(context -> context.securityContextRepository(securityContextRepository))

				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
						.sessionFixation(fixation -> fixation.changeSessionId()))

				.authorizeHttpRequests(auth -> auth
						//.requestMatchers("/api/**").authenticated()
						.requestMatchers("/", "/index.html", "/login.html", "/dashboard.html", "/css/**", "/js/**", "/images/**",
								"/api/auth/login", "/api/auth/csrf",
                                                                "/api/auth/forgot-password",
                                                                "/api/auth/verify-reset-otp",
                                                                "/api/auth/reset-password",
                                                                "/api/theme")
						.permitAll().requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers("/api/employee/**","/api/**").hasAnyRole("ADMIN", "EMPLOYEE").anyRequest()
						.authenticated())

				.formLogin(form -> form.disable()).httpBasic(basic -> basic.disable());

		return http.build();
	}
}
