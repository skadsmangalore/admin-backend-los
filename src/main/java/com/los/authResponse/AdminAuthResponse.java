package com.los.authResponse;

import java.time.LocalDateTime;

public record AdminAuthResponse(String id, String email, String role, LocalDateTime createdAt
,String token) { }