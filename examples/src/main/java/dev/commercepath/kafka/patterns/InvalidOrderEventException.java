package dev.commercepath.kafka.patterns;

/** The event can never be processed, however many times it is tried. */
public class InvalidOrderEventException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidOrderEventException(String message) {
        super(message);
    }
}
