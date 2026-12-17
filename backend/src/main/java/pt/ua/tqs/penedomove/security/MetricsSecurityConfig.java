package pt.ua.tqs.penedomove.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class MetricsSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain metricsFilterChain(HttpSecurity http, @Value("${penedomove.metrics.password:}") String password)
            throws Exception {
        var encoder= new BCryptPasswordEncoder();
        var users= password.isBlank()
                ? new InMemoryUserDetailsManager()
                : new InMemoryUserDetailsManager(
                        User.withUsername("metrics").password(encoder.encode(password)).roles("METRICS").build());
        var provider= new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        http
                .securityMatcher("/actuator/prometheus")
                .authenticationProvider(provider)
                .authorizeHttpRequests(requests -> requests.anyRequest().hasRole("METRICS"))
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }
}
