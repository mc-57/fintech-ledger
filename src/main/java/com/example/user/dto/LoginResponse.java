package com.example.user.dto;

public record LoginResponse (
        String accessToken,
        String tokenType
) {}
