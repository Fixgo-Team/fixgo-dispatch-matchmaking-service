package co.fixgo.dispatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Punto de entrada del microservicio de despacho de FixGo.
 * Cubre el emparejamiento y las ofertas por cercanía de las urgencias (RF3.5) y el aviso de urgencia sin respuesta (RF3.6).
 */
@SpringBootApplication
public class DispatchServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DispatchServiceApplication.class, args);
    }
}
