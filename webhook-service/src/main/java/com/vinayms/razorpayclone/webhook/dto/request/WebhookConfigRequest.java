package com.vinayms.razorpayclone.webhook.dto.request;

import com.vinayms.razorpayclone.webhook.validation.ValidWebhookEvents;
import com.vinayms.razorpayclone.webhook.validation.ValidWebhookUrl;
import jakarta.validation.constraints.NotNull;

public record WebhookConfigRequest(
        @ValidWebhookUrl String targetUrl,
        @ValidWebhookEvents String eventTypes,
        @NotNull Boolean active
) { }
