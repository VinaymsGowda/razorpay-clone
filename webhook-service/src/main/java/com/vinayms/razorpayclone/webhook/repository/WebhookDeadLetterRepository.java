package com.vinayms.razorpayclone.webhook.repository;

import com.vinayms.razorpayclone.webhook.entity.WebhookDeadLetter;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface WebhookDeadLetterRepository extends JpaRepository<WebhookDeadLetter, UUID> { }
