package co.fixgo.dispatch.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Publica DispatchProperties como bean.
 */
@Configuration
@EnableConfigurationProperties(DispatchProperties.class)
public class DispatchPropertiesConfig {
}
