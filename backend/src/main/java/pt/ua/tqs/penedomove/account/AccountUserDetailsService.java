package pt.ua.tqs.penedomove.account;

import java.util.Locale;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
class AccountUserDetailsService implements UserDetailsService {

    private final AccountRepository repository;

    AccountUserDetailsService(AccountRepository repository) {
        this.repository= repository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        var account= repository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
        return User.withUsername(account.email())
                .password(account.passwordHash() == null ? "" : account.passwordHash())
                .roles(account.role().name())
                .disabled(account.status() != AccountStatus.ACTIVE)
                .build();
    }
}
