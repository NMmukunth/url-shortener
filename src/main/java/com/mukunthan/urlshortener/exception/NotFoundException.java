package com.mukunthan.urlshortener.exception;

public class NotFoundException extends RuntimeException {
    public NotFoundException(String code) {
        super("Short link not found: " + code);
    }
}