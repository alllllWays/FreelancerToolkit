package com.freelancer.toolkit.auth.exception;

import com.freelancer.toolkit.common.exception.BusinessException;

public class DuplicateEmailException extends BusinessException {

    public DuplicateEmailException(String email) {
        super(409, "Email already registered");
    }
}
