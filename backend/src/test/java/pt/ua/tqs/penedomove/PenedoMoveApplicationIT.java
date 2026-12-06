package pt.ua.tqs.penedomove;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class PenedoMoveApplicationIT {

	@Test
	void contextLoads() {
		// Testa: que o contexto Spring Boot completo da aplicação arranca sem erros.
		// Como: arranca a aplicação com @SpringBootTest, sem pedidos HTTP nem asserções adicionais.
		// Espera: o arranque termina sem exceções, o que o próprio teste confirma.
	}

}
