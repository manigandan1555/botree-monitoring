package com.botree.admin.controller;

import com.botree.admin.service.AccessScopeService;
import com.botree.admin.stream.RealtimeHub;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events stream for Flutter / web clients. Open once; the server
 * pushes named events (alert.new, alert.updated, alert.comment, alert.mention,
 * alert.assigned) scoped to the signed-in user.
 *
 * <p>Flutter clients can consume this with the {@code flutter_client_sse}
 * package or a streamed {@code http.Request} against {@code text/event-stream}.
 * The connection stays open indefinitely; a {@code ping} event fires every
 * 30s so proxies don't drop it.
 *
 * <p>FCM is still used for background / killed-app wakeups — SSE is only
 * useful while the app is in the foreground.
 */
@RestController
@RequestMapping("/api/v1/stream")
@RequiredArgsConstructor
public class StreamController {

    private final RealtimeHub hub;
    private final AccessScopeService scope;

    @GetMapping(value = "/alerts", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public SseEmitter stream() {
        return hub.register(scope.currentScope().getUserId());
    }
}
