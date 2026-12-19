package com.botree.admin.controller;

import com.botree.admin.attachment.AttachmentStore;
import com.botree.admin.entity.AlertAttachment;
import com.botree.admin.repository.AlertAttachmentRepo;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Human-facing attachment CRUD. Upload is multipart; download streams the
 * file. Scope-filtered via the alert's client — users can only see files
 * attached to alerts in their visible scope.
 *
 * Agents attach files via {@link IngestionController#alertWithAttachment}.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/alerts/{alertId}/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private final AlertAttachmentRepo attachments;
    private final AlertEventRepo alerts;
    private final AttachmentStore store;
    private final AccessScopeService scope;

    @GetMapping
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public List<AlertAttachment> list(@PathVariable Long alertId) {
        guardAlertInScope(alertId);
        return attachments.findByAlertIdOrderByUploadedAtDesc(alertId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public AlertAttachment upload(@PathVariable Long alertId,
                                    @RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty())
            throw new IllegalArgumentException("file is required");
        guardAlertInScope(alertId);
        Long me = scope.currentScope().getUserId();
        String ref = store.save(alertId, file.getOriginalFilename(), file.getInputStream());
        return attachments.save(AlertAttachment.builder()
                .alertId(alertId)
                .filename(file.getOriginalFilename() == null ? "file" : file.getOriginalFilename())
                .contentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType())
                .sizeBytes(file.getSize())
                .storageType("DISK")
                .storageRef(ref)
                .uploadedBy(me)
                .build());
    }

    @GetMapping("/{attId}")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public ResponseEntity<InputStreamResource> download(@PathVariable Long alertId,
                                                          @PathVariable Long attId) throws IOException {
        guardAlertInScope(alertId);
        AlertAttachment a = attachments.findById(attId).orElseThrow();
        if (!a.getAlertId().equals(alertId))
            throw new IllegalArgumentException("attachment does not belong to this alert");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + a.getFilename() + "\"")
                .contentType(MediaType.parseMediaType(a.getContentType()))
                .contentLength(a.getSizeBytes())
                .body(new InputStreamResource(store.open(a.getStorageRef())));
    }

    @DeleteMapping("/{attId}")
    @PreAuthorize("@perm.has('ALERT_VIEW_DETAIL')")
    public Map<String, Object> delete(@PathVariable Long alertId, @PathVariable Long attId) {
        guardAlertInScope(alertId);
        AlertAttachment a = attachments.findById(attId).orElseThrow();
        if (!a.getAlertId().equals(alertId))
            throw new IllegalArgumentException("attachment does not belong to this alert");
        var s = scope.currentScope();
        boolean isMine = a.getUploadedBy() != null && a.getUploadedBy().equals(s.getUserId());
        boolean isMod  = s.getRoles() != null &&
                (s.getRoles().contains("ADMIN") || s.getRoles().contains("TECH_HEAD"));
        if (!isMine && !isMod)
            throw new IllegalArgumentException("not allowed to delete this attachment");
        store.delete(a.getStorageRef());
        attachments.deleteById(attId);
        return Map.of("status", "deleted");
    }

    private void guardAlertInScope(Long alertId) {
        var a = alerts.findById(alertId).orElseThrow();
        if (!scope.currentScope().getClientIds().contains(a.getClientId()))
            throw new IllegalArgumentException("alert out of scope");
    }
}
