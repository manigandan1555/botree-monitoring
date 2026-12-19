package com.botree.agent.monitor.common;

import com.botree.agent.channel.AlertDispatcher;
import com.botree.agent.config.PortCheckProperties;
import com.botree.agent.configsync.AgentContext;
import com.botree.agent.ingest.AdminIngestClient;
import com.botree.agent.model.AlertEvent;
import com.botree.agent.model.AlertType;
import com.botree.agent.model.ModuleType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.RandomAccessFile;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Probes each configured TCP endpoint on a schedule. For a client box running
 * Haleon SFA on 9001/9002/9003, add one check per port + its log file. When a
 * probe fails (connection refused / timeout) the monitor dispatches a CRITICAL
 * alert and ships the tail of the app's log file as an attachment.
 *
 * <p>State is in-memory: the monitor tracks the last-known up/down of each
 * check so repeated failures don't spam alerts — only the transition OPEN→DOWN
 * raises a CRITICAL, and DOWN→UP raises an INFO "recovered" note.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PortHealthMonitor {

    private final PortCheckProperties props;
    private final AgentContext ctx;
    private final AlertDispatcher dispatcher;
    private final AdminIngestClient admin;

    /** Checksum state per check name: true = last probe succeeded. */
    private final Map<String, Boolean> lastUp = new ConcurrentHashMap<>();

    @Scheduled(cron = "${monitor.ports.cron:0/30 * * * * *}")
    public void probe() {
        if (!props.isEnabled() || props.getChecks() == null || props.getChecks().isEmpty()) return;
        for (PortCheckProperties.Check c : props.getChecks()) {
            try { probeOne(c); }
            catch (Exception e) { log.warn("port probe {}:{} failed: {}", c.getHost(), c.getPort(), e.getMessage()); }
        }
    }

    private void probeOne(PortCheckProperties.Check c) {
        String key = c.getName() == null ? c.getHost() + ":" + c.getPort() : c.getName();
        boolean reachable = reachable(c.getHost(), c.getPort(), props.getConnectTimeoutMs());
        Boolean prev = lastUp.put(key, reachable);

        if (!reachable) {
            if (Boolean.FALSE.equals(prev)) return; // already alerted on previous tick; don't duplicate
            fireDownAlert(c);
        } else if (Boolean.FALSE.equals(prev)) {
            fireRecoveryAlert(c);
        }
    }

    private boolean reachable(String host, int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void fireDownAlert(PortCheckProperties.Check c) {
        ModuleType mod = parseModule(c.getModule());
        Map<String, Object> payload = new HashMap<>();
        payload.put("host", c.getHost());
        payload.put("port", c.getPort());
        if (c.getLogFile() != null) payload.put("logFile", c.getLogFile());

        AlertEvent e = AlertEvent.builder()
                .module(mod)
                .category("PORT_UNREACHABLE")
                .type(AlertType.CRITICAL)
                .title("Port unreachable: " + (c.getName() == null ? c.getHost() + ":" + c.getPort() : c.getName()))
                .message("TCP connect failed to " + c.getHost() + ":" + c.getPort())
                .dedupKey("port|" + c.getHost() + ":" + c.getPort())
                .payload(payload)
                .build();

        byte[] tail = tailLog(c);
        if (tail != null && tail.length > 0) {
            // Send alert + log tail in one atomic multipart POST so admin UI
            // never shows an alert whose attachment hasn't landed yet.
            admin.sendAlertWithAttachment(e, tail, logFilename(c), "text/plain; charset=utf-8");
        } else {
            // Still fire through the normal dispatcher so local Teams/Email run.
            dispatcher.dispatch(e);
        }
        log.warn("PORT DOWN: {} ({}:{}) — alert dispatched (tail bytes={})",
                c.getName(), c.getHost(), c.getPort(), tail == null ? 0 : tail.length);
    }

    private void fireRecoveryAlert(PortCheckProperties.Check c) {
        dispatcher.dispatch(AlertEvent.builder()
                .module(parseModule(c.getModule()))
                .category("PORT_RECOVERED")
                .type(AlertType.INFO)
                .title("Port recovered: " + (c.getName() == null ? c.getHost() + ":" + c.getPort() : c.getName()))
                .message("TCP connect succeeded to " + c.getHost() + ":" + c.getPort())
                .dedupKey("port-recovered|" + c.getHost() + ":" + c.getPort())
                .build());
        log.info("PORT UP: {} ({}:{})", c.getName(), c.getHost(), c.getPort());
    }

    /** Last N bytes of the log file, trimmed to the first newline so output is clean. */
    private byte[] tailLog(PortCheckProperties.Check c) {
        if (c.getLogFile() == null || c.getLogFile().isBlank()) return null;
        Path path = Path.of(c.getLogFile());
        if (!Files.isReadable(path)) {
            log.debug("logFile not readable: {}", path);
            return null;
        }
        try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
            long size   = raf.length();
            int  take   = (int) Math.min(size, props.getLogTailBytes());
            long offset = size - take;
            raf.seek(offset);
            byte[] buf = new byte[take];
            int read = raf.read(buf);
            if (read <= 0) return new byte[0];
            // Trim partial first line unless we grabbed the whole file.
            if (offset > 0) {
                int nl = 0;
                while (nl < read && buf[nl] != '\n') nl++;
                if (nl < read - 1) {
                    byte[] trimmed = new byte[read - (nl + 1)];
                    System.arraycopy(buf, nl + 1, trimmed, 0, trimmed.length);
                    return trimmed;
                }
            }
            if (read == buf.length) return buf;
            byte[] exact = new byte[read];
            System.arraycopy(buf, 0, exact, 0, read);
            return exact;
        } catch (Exception e) {
            log.warn("failed to tail {}: {}", path, e.getMessage());
            return null;
        }
    }

    private String logFilename(PortCheckProperties.Check c) {
        if (c.getLogFile() == null) return "tail.log";
        String p = c.getLogFile();
        int slash = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
        String name = slash >= 0 ? p.substring(slash + 1) : p;
        return name + ".tail";
    }

    private ModuleType parseModule(String m) {
        if (m == null) return null;
        try { return ModuleType.valueOf(m.toUpperCase()); }
        catch (IllegalArgumentException e) { return null; }
    }
}
