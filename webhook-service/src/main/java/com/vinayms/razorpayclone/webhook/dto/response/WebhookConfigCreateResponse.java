package com.vinayms.razorpayclone.webhook.dto.response;

public record WebhookConfigCreateResponse(WebhookConfigResponse webhook, String secret) { }
