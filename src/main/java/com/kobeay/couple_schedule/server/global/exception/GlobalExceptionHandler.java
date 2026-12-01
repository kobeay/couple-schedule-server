package com.kobeay.couple_schedule.server.global.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

// 모든 Controller에서 발생하는 예외를 공통으로 받아서 처리하는 클래스
@RestControllerAdvice
public class GlobalExceptionHandler {
    // 회원가입 시 이메일 중복 400 반환
    @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<String> handleIllegalArgumentException(
                IllegalArgumentException e
    ){
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(e.getMessage());
        }
    // 필수 입력값 누락 400 반환
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> handleValidationException(
            MethodArgumentNotValidException e
    ) {
        String message = e.getBindingResult()
                .getFieldErrors()
                .get(0)
                .getDefaultMessage();

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(message);
    }

    // Refresh Token 인증 실패 시 401 반환
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<String> handleBadCredentialsException(
            BadCredentialsException e
    ) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(e.getMessage());
    }

    // 이미지 용량 초과 시 413 반환
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException e
    ) {
        return ResponseEntity
                .status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body("이미지 용량은 10MB 이하여야 합니다.");
    }

    // 잘못된 multipart 요청 시 400 반환
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<String> handleMultipartException(
            MultipartException e
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body("잘못된 파일 업로드 요청입니다.");
    }
}