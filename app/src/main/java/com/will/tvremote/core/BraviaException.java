package com.will.tvremote.core;

import java.io.IOException;

/** Error raised by a TV client, carrying a machine readable kind and a user friendly message. */
public class BraviaException extends IOException {
    public static final String AUTH = "AUTH";
    public static final String UNSUPPORTED = "UNSUPPORTED";
    public static final String CONNECTION = "CONNECTION";
    public static final String TIMEOUT = "TIMEOUT";
    public static final String TV = "TV";
    public static final String HTTP = "HTTP";
    public static final String BAD_RESPONSE = "BAD_RESPONSE";

    public final String kind;

    public BraviaException(String kind, String message) {
        super(message);
        this.kind = kind;
    }

    public BraviaException(String kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }
}
