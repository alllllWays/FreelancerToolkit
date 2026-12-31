package com.freelancer.toolkit.common.exception;

import lombok.Getter;

import java.util.List;

@Getter
public class BusinessException extends RuntimeException {

    private final int code;
    private final List<com.freelancer.toolkit.common.response.ApiResponse.FieldError> fieldErrors;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
        this.fieldErrors = null;
    }

    public BusinessException(int code, String message, List<com.freelancer.toolkit.common.response.ApiResponse.FieldError> fieldErrors) {
        super(message);
        this.code = code;
        this.fieldErrors = fieldErrors;
    }
}
