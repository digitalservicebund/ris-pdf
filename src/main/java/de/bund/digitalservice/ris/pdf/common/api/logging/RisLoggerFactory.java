package de.bund.digitalservice.ris.pdf.common.api.logging;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.slf4j.LoggerFactory;

/**
 * Factory class for producing custom {@link RisLogger} instances wrapping standard SLF4J loggers.
 *
 * <p>Serves as the primary logger instantiation factory, intended for automated binding via
 * Lombok's {@code @CustomLog} annotation.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class RisLoggerFactory {

  /**
   * Obtains a {@link RisLogger} configured for the specified class context.
   *
   * @param clazz class whose name identifies the logger
   * @return logger configured with the class context
   */
  public static RisLogger getLogger(Class<?> clazz) {
    return new RisLogger(LoggerFactory.getLogger(clazz));
  }

  /**
   * Obtains a {@link RisLogger} configured with an explicit logger name.
   *
   * @param name name identifying the logger
   * @return logger configured with the supplied name
   */
  public static RisLogger getLogger(String name) {
    return new RisLogger(LoggerFactory.getLogger(name));
  }
}
