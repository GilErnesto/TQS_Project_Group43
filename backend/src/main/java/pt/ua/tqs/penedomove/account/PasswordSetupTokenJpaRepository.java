package pt.ua.tqs.penedomove.account;

import org.springframework.data.jpa.repository.JpaRepository;

interface PasswordSetupTokenJpaRepository extends JpaRepository<PasswordSetupTokenEntity, String> {
}
