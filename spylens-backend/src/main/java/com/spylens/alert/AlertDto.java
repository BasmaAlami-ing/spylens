package com.spylens.alert;

import com.spylens.entity.Alert;

public record AlertDto(
        Long    id,
        Long    productId,
        String  productTitle,
        String  type,
        Double  threshold,
        String  channel,
        boolean active
) {
    public static AlertDto from(Alert a) {
        return new AlertDto(
                a.getId(),
                a.getProduct().getId(),
                a.getProduct().getTitle(),
                a.getType().name(),
                a.getThreshold() != null ? a.getThreshold().doubleValue() : null,
                a.getChannel().name(),
                a.isActive()
        );
    }
}
