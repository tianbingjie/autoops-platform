package com.company.ops.config;

import com.company.ops.auth.security.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
                                            SecurityErrorWriter errorWriter) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                errorWriter.write(request, response, 401, "Unauthorized", "未认证或令牌无效"))
                        .accessDeniedHandler((request, response, exception) ->
                                errorWriter.write(request, response, 403, "Forbidden", "没有访问权限")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/error", "/api/system/health",
                                "/ws/ssh-terminal").permitAll()
                        .requestMatchers("/api/runner-work/**").permitAll()
                        .requestMatchers("/api/api-tokens", "/api/api-tokens/**").hasAuthority("INTERACTIVE_LOGIN")
                        .requestMatchers(HttpMethod.GET, "/api/users", "/api/users/**").hasAuthority("user:read")
                        .requestMatchers("/api/users", "/api/users/**").hasAuthority("user:write")
                        .requestMatchers(HttpMethod.GET, "/api/roles").hasAuthority("user:read")
                        .requestMatchers(HttpMethod.GET, "/api/assets/*/connection").hasAuthority("asset:credential")
                        .requestMatchers(HttpMethod.PUT, "/api/assets/*/connection").hasAuthority("asset:credential")
                        .requestMatchers(HttpMethod.DELETE, "/api/assets/*/connection").hasAuthority("asset:credential")
                        .requestMatchers(HttpMethod.POST, "/api/assets/*/ssh-host-key/scan").hasAuthority("asset:credential")
                        .requestMatchers(HttpMethod.POST, "/api/assets/*/connection/test").hasAuthority("asset:connect")
                        .requestMatchers(HttpMethod.GET, "/api/assets/*/console/commands").hasAuthority("asset:console")
                        .requestMatchers(HttpMethod.POST, "/api/assets/*/console/execute").hasAuthority("asset:console")
                        .requestMatchers(HttpMethod.POST, "/api/assets/*/terminal/tickets").hasAuthority("asset:console")
                        .requestMatchers(HttpMethod.GET, "/api/assets/*/files/download").hasAuthority("asset:file:read")
                        .requestMatchers(HttpMethod.POST, "/api/assets/*/files/upload").hasAuthority("asset:file:write")
                        .requestMatchers("/api/terminal-sessions", "/api/terminal-sessions/**").hasAuthority("asset:terminal:manage")
                        .requestMatchers(HttpMethod.GET, "/api/quick-commands", "/api/quick-commands/**").hasAuthority("quick-command:read")
                        .requestMatchers(HttpMethod.POST, "/api/quick-commands/execute").hasAuthority("quick-command:execute")
                        .requestMatchers("/api/quick-commands", "/api/quick-commands/**").hasAuthority("quick-command:manage")
                        .requestMatchers(HttpMethod.GET, "/api/alerts", "/api/alerts/**", "/api/alert-rules", "/api/alert-rules/**", "/api/maintenance-windows", "/api/maintenance-windows/**").hasAuthority("monitor:read")
                        .requestMatchers("/api/alerts", "/api/alerts/**").hasAuthority("alert:handle")
                        .requestMatchers("/api/alert-rules", "/api/alert-rules/**", "/api/maintenance-windows", "/api/maintenance-windows/**").hasAuthority("monitor:write")
                        .requestMatchers(HttpMethod.GET, "/api/applications", "/api/applications/**", "/api/services", "/api/services/**").hasAuthority("topology:read")
                        .requestMatchers("/api/applications", "/api/applications/**", "/api/services", "/api/services/**").hasAuthority("topology:write")
                        .requestMatchers(HttpMethod.GET, "/api/job-schedules", "/api/job-schedules/**").hasAuthority("schedule:read")
                        .requestMatchers(HttpMethod.POST, "/api/job-schedules/*/run").hasAuthority("job:execute")
                        .requestMatchers("/api/job-schedules", "/api/job-schedules/**").hasAuthority("schedule:write")
                        .requestMatchers(HttpMethod.POST, "/api/access-requests/*/review", "/api/access-requests/*/revoke").hasAuthority("access:approve")
                        .requestMatchers(HttpMethod.GET, "/api/access-requests", "/api/access-requests/**").hasAuthority("access:read")
                        .requestMatchers(HttpMethod.POST, "/api/access-requests").hasAuthority("access:request")
                        .requestMatchers(HttpMethod.POST, "/api/work-orders/*/approve", "/api/work-orders/*/reject").hasAuthority("workorder:approve")
                        .requestMatchers(HttpMethod.GET, "/api/work-orders", "/api/work-orders/**").hasAuthority("workorder:read")
                        .requestMatchers(HttpMethod.POST, "/api/work-orders").hasAuthority("workorder:create")
                        .requestMatchers("/api/work-orders", "/api/work-orders/**").hasAuthority("workorder:manage")
                        .requestMatchers(HttpMethod.GET, "/api/assets", "/api/assets/**").hasAuthority("asset:read")
                        .requestMatchers("/api/assets", "/api/assets/**").hasAuthority("asset:write")
                        .requestMatchers(HttpMethod.GET, "/api/audit-logs", "/api/audit-logs/**").hasAuthority("audit:read")
                        .requestMatchers(HttpMethod.GET, "/api/job-templates", "/api/job-templates/**").hasAuthority("template:read")
                        .requestMatchers("/api/job-templates", "/api/job-templates/**").hasAuthority("template:write")
                        .requestMatchers(HttpMethod.GET, "/api/jobs", "/api/jobs/**").hasAuthority("job:read")
                        .requestMatchers(HttpMethod.POST, "/api/jobs/*/approve", "/api/jobs/*/reject").hasAuthority("job:approve")
                        .requestMatchers(HttpMethod.POST, "/api/jobs/*/queue").hasAuthority("job:execute")
                        .requestMatchers(HttpMethod.POST, "/api/jobs/*/cancel").hasAuthority("job:cancel")
                        .requestMatchers(HttpMethod.POST, "/api/jobs").hasAuthority("job:create")
                        .requestMatchers("/api/runners", "/api/runners/**").hasAuthority("runner:manage")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
