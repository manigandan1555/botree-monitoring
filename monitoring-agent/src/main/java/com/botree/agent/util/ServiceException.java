package com.botree.agent.util;

public final class ServiceException extends RuntimeException {

    private static final long serialVersionUID = -5014908639033567980L;

    public ServiceException() { super(); }
    public ServiceException(final String message) { super(message); }
    public ServiceException(final Throwable throwable) { super(throwable); }
    public ServiceException(final String message, final Throwable throwable) { super(message, throwable); }
}
