package com.vinayms.razorpayclone.messaging.dlq;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Internal (not routed by the gateway) endpoints to inspect and manually replay DLQ rows. */
@RestController
@RequestMapping("/internal/dlq")
@RequiredArgsConstructor
public class DlqAdminController {

    private final DlqService dlqService;

    @GetMapping
    public List<DlqView> list(@RequestParam(defaultValue = "PENDING") DlqStatus status,
                              @RequestParam(defaultValue = "50") int limit) {
        return dlqService.list(status, limit).stream().map(DlqView::of).toList();
    }

    @PostMapping("/{id}/replay")
    public DlqView replay(@PathVariable UUID id) {
        return DlqView.of(dlqService.requeue(id));
    }

    public record DlqView(UUID id, DlqSource source, DlqStatus status, String eventId, String eventType,
                          String originalTopic, Integer replayCount, String error,
                          LocalDateTime createdAt, LocalDateTime nextAttemptAt) {
        static DlqView of(DlqEvent e) {
            return new DlqView(e.getId(), e.getSource(), e.getStatus(), e.getEventId(), e.getEventType(),
                    e.getOriginalTopic(), e.getReplayCount(), e.getError(), e.getCreatedAt(), e.getNextAttemptAt());
        }
    }
}
