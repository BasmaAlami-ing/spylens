package com.spylens.alert;

import com.spylens.entity.Alert.AlertType;
import com.spylens.entity.Alert.Channel;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateAlertRequest(
        @NotNull Long productId,
        @NotNull AlertType type,
        @DecimalMin("0.0") BigDecimal threshold,   // seuil en % ou valeur absolue
        @NotNull Channel channel
) {}
