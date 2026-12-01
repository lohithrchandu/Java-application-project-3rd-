package com.gather.backend.api.dto;

import java.util.List;

public record PaymentResponse(
        String status,
        String failureDescription,
        List<String> orderIds) {
}
