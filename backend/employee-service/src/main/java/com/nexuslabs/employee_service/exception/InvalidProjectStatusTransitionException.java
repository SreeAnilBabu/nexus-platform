package com.nexuslabs.employee_service.exception;

import com.nexuslabs.employee_service.entity.ProjectStatus;

public class InvalidProjectStatusTransitionException
        extends RuntimeException {

    public InvalidProjectStatusTransitionException(
            ProjectStatus currentStatus,
            ProjectStatus requestedStatus) {

        super("Cannot transition project from "
                + currentStatus
                + " to "
                + requestedStatus);
    }
}
