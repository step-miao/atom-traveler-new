package com.atomtraveler.logging;

import com.atomtraveler.exception.ApiException;

import java.net.SocketTimeoutException;

public final class LogSupport {

    private LogSupport() {
    }

    public static long elapsedMillis(long startNanos) {
        return Math.max(0, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    public static String errorCode(ApiException ex) {
        return ex.getError() == null || ex.getError().isBlank() ? "request_failed" : ex.getError();
    }

    public static String errorClass(Throwable throwable) {
        return throwable == null ? "unknown" : throwable.getClass().getSimpleName();
    }

    public static boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    public static String moduleForPath(String path) {
        if (path == null) {
            return "request";
        }
        if (path.startsWith("/api/auth/")) {
            return "auth";
        }
        if (path.startsWith("/api/admin/")) {
            return "admin";
        }
        return switch (path) {
            case "/api/route-plan" -> "route-plan";
            case "/api/travel-ai" -> "travel-ai";
            case "/api/spot-analysis" -> "spot-analysis";
            case "/api/trajectory-analysis" -> "trajectory-analysis";
            case "/api/path-completion" -> "path-completion";
            case "/api/place-search" -> "location-query";
            case "/api/travel-leg" -> "travel-leg";
            default -> "request";
        };
    }
}
