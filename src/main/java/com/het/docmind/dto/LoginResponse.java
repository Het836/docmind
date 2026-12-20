package com.het.docmind.dto;

public record LoginResponse(
        String accessToken,
        UserDto user
) {
}
