package com.botree.admin.audit;

import com.botree.admin.entity.AuditLog;
import com.botree.admin.repository.AuditLogRepo;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuditAspect {

    private final AuditLogRepo repo;
    private final ObjectMapper mapper = new ObjectMapper();

    @Around("@annotation(com.botree.admin.audit.Audited)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        Object result = pjp.proceed();
        try { persist(pjp, result); } catch (Exception e) { log.warn("audit persist failed: {}", e.getMessage()); }
        return result;
    }

    private void persist(ProceedingJoinPoint pjp, Object result) {
        var sig = (MethodSignature) pjp.getSignature();
        Audited ann = sig.getMethod().getAnnotation(Audited.class);

        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        Long userId = a == null ? null : safeLong(a.getName());

        HttpServletRequest req = currentRequest();
        AuditLog log = AuditLog.builder()
                .userId(userId)
                .username(a == null ? null : a.getName())
                .action(ann.action())
                .targetType(ann.targetType())
                .afterJson(json(result))
                .beforeJson(json(pjp.getArgs().length == 0 ? null : Arrays.asList(pjp.getArgs())))
                .ip(req == null ? null : clientIp(req))
                .userAgent(req == null ? null : req.getHeader("User-Agent"))
                .build();
        repo.save(log);
    }

    private HttpServletRequest currentRequest() {
        var attrs = RequestContextHolder.getRequestAttributes();
        return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
    }
    private String clientIp(HttpServletRequest r) {
        String xf = r.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            String[] parts = xf.split(",");
            if (parts.length > 0 && !parts[0].isBlank()) return parts[0].trim();
        }
        return r.getRemoteAddr();
    }
    private String json(Object o) {
        if (o == null) return null;
        try { return mapper.writeValueAsString(o); } catch (Exception e) { return null; }
    }
    private Long safeLong(String s) { try { return Long.valueOf(s); } catch (Exception e) { return null; } }
}
