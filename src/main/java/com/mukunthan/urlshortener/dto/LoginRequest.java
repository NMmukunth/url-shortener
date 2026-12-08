// LoginRequest.java
package com.mukunthan.urlshortener.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank String email, @NotBlank String password) {
}