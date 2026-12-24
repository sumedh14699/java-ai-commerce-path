package dev.commercepath.observability;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.LoggerFactory;

/** Keeps each log line of one logger with the trace id that was in the MDC when it was written. */
final class CapturedLogs extends AppenderBase<ILoggingEvent> implements AutoCloseable {

    record Line(String message, String traceId) {}

    final List<Line> lines = new CopyOnWriteArrayList<>();
    private final Logger logger;

    CapturedLogs(Class<?> source) {
        logger = (Logger) LoggerFactory.getLogger(source);
        start();
        logger.addAppender(this);
    }

    @Override
    protected void append(ILoggingEvent event) {
        lines.add(new Line(event.getFormattedMessage(), event.getMDCPropertyMap().get("traceId")));   // read now, on its thread
    }

    @Override
    public void close() {
        logger.detachAppender(this);
        stop();
    }
}
