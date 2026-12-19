package com.botree.admin.exception;

/**
 * Thrown when a lookup for a specific entity fails. Mapped to 404 with a
 * human-friendly "Alert 123 not found" message. Prefer this over the generic
 * {@link java.util.NoSuchElementException} that {@code .orElseThrow()}
 * produces — it lets the handler render the real resource type + id.
 */
public final class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String resource;
    private final Object id;

    public ResourceNotFoundException(final String resourceIn, final Object idIn) {
        super(resourceIn + " " + idIn + " not found");
        this.resource = resourceIn;
        this.id = idIn;
    }

    public ResourceNotFoundException(final String message) {
        super(message);
        this.resource = null;
        this.id = null;
    }

    public String getResource() { return resource; }
    public Object getId()       { return id; }
}
