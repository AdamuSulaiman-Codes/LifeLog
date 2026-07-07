package com.achlys20.LifeLog.aspect;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class ServiceLoggingAspect {

    private static final Logger log = LoggerFactory.getLogger(ServiceLoggingAspect.class);

    // Deliberately scoped to the service layer only — not controllers (already logged by
    // access logs) and not repositories (too noisy, too frequent, low signal per call).
    @Around("execution(* com.achlys20.LifeLog.service..*(..))")
    public Object logServiceCall(ProceedingJoinPoint pjp) throws Throwable {
        String signature = pjp.getSignature().toShortString();
        long start = System.currentTimeMillis();
        try {
            Object result = pjp.proceed();
            long elapsed = System.currentTimeMillis() - start;
            if (elapsed > 500) {
                // only log slow calls at INFO — keep normal-speed calls at DEBUG so
                // production logs aren't flooded on every single request
                log.info("{} took {}ms", signature, elapsed);
            } else {
                log.debug("{} took {}ms", signature, elapsed);
            }
            return result;
        } catch (Exception e) {
            log.error("{} threw {}: {}", signature, e.getClass().getSimpleName(), e.getMessage());
            throw e;
        }
    }
}