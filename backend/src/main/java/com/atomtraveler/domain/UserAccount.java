package com.atomtraveler.domain;

import java.time.LocalDateTime;

public class UserAccount {
    private Long id;
    private String username;
    private String passwordHash;
    private String status;
    private boolean academicAccess;
    private LocalDateTime academicAccessExpiresAt;
    private int tokenVersion;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isAcademicAccess() {
        return academicAccess;
    }

    public void setAcademicAccess(boolean academicAccess) {
        this.academicAccess = academicAccess;
    }

    public LocalDateTime getAcademicAccessExpiresAt() {
        return academicAccessExpiresAt;
    }

    public void setAcademicAccessExpiresAt(LocalDateTime academicAccessExpiresAt) {
        this.academicAccessExpiresAt = academicAccessExpiresAt;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public void setTokenVersion(int tokenVersion) {
        this.tokenVersion = tokenVersion;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }
}
