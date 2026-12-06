package co.fixgo.dispatch.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Activa el temporizador de las tandas (RF3.5) y del aviso sin respuesta (RF3.6).
 * Se apaga con FIXGO_DISPATCH_SCHEDULER_ENABLED=false (por ejemplo, en pruebas).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "fixgo.dispatch.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
