package com.mindspace.billing.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Starting an upgrade.
 *
 * @param planCode which plan to buy, e.g. PREMIUM
 */
public record StartCheckoutRequest(

        @NotBlank(message = "Please choose a plan.")
        String planCode
) {
}
