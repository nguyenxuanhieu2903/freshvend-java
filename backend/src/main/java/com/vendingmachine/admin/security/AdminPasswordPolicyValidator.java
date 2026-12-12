package com.vendingmachine.admin.security;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
public class AdminPasswordPolicyValidator {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    public ValidationResult validate(String password) {
        List<String> violations = new ArrayList<>();
        if (password == null || password.isEmpty()) {
            violations.add("Mật khẩu không được để trống.");
            return new ValidationResult(false, Collections.unmodifiableList(violations));
        }

        if (password.length() < MIN_LENGTH) {
            violations.add("Mật khẩu phải có ít nhất " + MIN_LENGTH + " ký tự.");
        }
        if (password.length() > MAX_LENGTH) {
            violations.add("Mật khẩu không được vượt quá " + MAX_LENGTH + " ký tự.");
        }

        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        boolean hasWhitespace = false;

        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else if (Character.isWhitespace(c)) {
                hasWhitespace = true;
            } else {
                hasSpecial = true;
            }
        }

        if (hasWhitespace) {
            violations.add("Mật khẩu không được chứa khoảng trắng.");
        }
        if (!hasUpper) {
            violations.add("Mật khẩu phải chứa ít nhất 1 chữ cái viết hoa.");
        }
        if (!hasLower) {
            violations.add("Mật khẩu phải chứa ít nhất 1 chữ cái viết thường.");
        }
        if (!hasDigit) {
            violations.add("Mật khẩu phải chứa ít nhất 1 chữ số.");
        }
        if (!hasSpecial) {
            violations.add("Mật khẩu phải chứa ít nhất 1 ký tự đặc biệt.");
        }

        return new ValidationResult(violations.isEmpty(), Collections.unmodifiableList(violations));
    }

    public void validateOrThrow(String password) {
        ValidationResult result = validate(password);
        if (!result.valid()) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    String.join(" ", result.violations()),
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    public record ValidationResult(boolean valid, List<String> violations) {
    }
}
