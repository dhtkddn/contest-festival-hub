package kr.yeollimpyo.common.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

/**
 * 무상태 인증(ADR-0020). 조회는 모두 공개이고 /api/v1/me/** 는 회원, /api/v1/admin/** 는 관리자만 쓴다(ADR-0022).
 * 세션과 CSRF 토큰은 쓰지 않는다(인증은 Authorization 헤더, 쿠키는 SameSite=Strict 재발급 전용).
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    /** 가져오기 명령처럼 웹 서버 없이 뜰 때는 만들지 않는다. */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper json) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/me", "/api/v1/me/**").hasRole("USER")
                        .requestMatchers("/api/v1/admin/auth/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().permitAll())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(jwtConverter()))
                        .authenticationEntryPoint((req, res, e) -> write(res, json, HttpStatus.UNAUTHORIZED,
                                "UNAUTHORIZED", "로그인이 필요해요."))
                        .accessDeniedHandler((req, res, e) -> write(res, json, HttpStatus.FORBIDDEN,
                                "FORBIDDEN", "이 작업을 할 권한이 없어요.")))
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> write(res, json,
                        HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "로그인이 필요해요.")));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(AccessTokens tokens) {
        return tokens.decoder();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    private static JwtAuthenticationConverter jwtConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            String role = jwt.getClaimAsString("role");
            if (role == null) return List.of();
            // 관리자 역할은 관리자 로그인으로 나온 토큰(subject가 admin:으로 시작)에만 인정한다.
            // 회원 테이블의 role 값이 어떻게 되든 회원 토큰이 관리자 주소에 닿지 못하게 한다.
            boolean adminSubject = jwt.getSubject() != null && jwt.getSubject().startsWith(CurrentAdmin.PREFIX);
            if (role.startsWith("ADMIN") != adminSubject) return List.of();
            return List.of(new SimpleGrantedAuthority("ROLE_" + role));
        });
        return converter;
    }

    /** 필터 단계의 오류도 컨트롤러 오류와 같은 problem+json으로 낸다. */
    private static void write(HttpServletResponse res, ObjectMapper json, HttpStatus status, String code, String detail)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        json.writeValue(res.getOutputStream(), problem);
    }
}
