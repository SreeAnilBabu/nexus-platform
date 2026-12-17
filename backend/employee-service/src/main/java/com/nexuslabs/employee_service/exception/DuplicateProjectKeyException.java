package com.nexuslabs.employee_service.exception;

public class DuplicateProjectKeyException extends RuntimeException {

    public DuplicateProjectKeyException(String projectKey) {
        super("Project already exists with key: " + projectKey);
    }
}