package com.vinayms.razorpayclone.common.advices;

import com.vinayms.razorpayclone.common.exceptions.BadRequestException;
import com.vinayms.razorpayclone.common.exceptions.ConflictException;
import com.vinayms.razorpayclone.common.exceptions.DuplicateResourceException;
import com.vinayms.razorpayclone.common.exceptions.ResourceNotFoundException;
import com.vinayms.razorpayclone.common.exceptions.RateLimitExceededException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.databind.exc.InvalidFormatException;

import java.util.DuplicateFormatFlagsException;
import java.util.List;


@RestControllerAdvice
public class GlobalExceptionHandler {


    @ExceptionHandler({ConflictException.class, DuplicateResourceException.class})
    public ResponseEntity<ApiResponse<?>> handleConflictResourceException(Exception e) {
        String message = e.getLocalizedMessage();
        ApiError apiError=ApiError.builder().message(message).build();
        ApiResponse<?> apiResponse=new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(apiResponse);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<?>> handleResourceNotFoundException(ResourceNotFoundException e) {
        String message = e.getLocalizedMessage();
        ApiError apiError=ApiError.builder().message(message).build();
        ApiResponse<?> apiResponse=new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(apiResponse);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<?>> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        String message = "BAD Request";
        List<SubErrors> fieldErrors = e.getBindingResult().getFieldErrors()
                .stream()
                .map(fieldError -> SubErrors.builder()
                        .field(fieldError.getField())
                        .message(fieldError.getDefaultMessage())
                        .build())
                .toList();
        ApiError apiError=ApiError.builder().message(message).subErrors(fieldErrors).build();
        ApiResponse<?> apiResponse=new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiResponse);
    }

    @ExceptionHandler({BadRequestException.class, InvalidFormatException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiResponse<?>> handleBadRequestException(Exception e) {
        String message = e.getLocalizedMessage();
        ApiError apiError=ApiError.builder().message(message).build();
        ApiResponse<?> apiResponse=new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiResponse);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiResponse<?>> handleRateLimitExceededException(RateLimitExceededException e) {
        ApiError apiError = ApiError.builder().message(e.getLocalizedMessage()).build();
        ApiResponse<?> apiResponse = new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(apiResponse);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<?>> handleBadCredsException(BadCredentialsException e) {
        String message = "Invalid Credentials";
        ApiError apiError=ApiError.builder().message(message).build();
        ApiResponse<?> apiResponse=new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(apiResponse);
    }

    // JWT parsing now happens in the api-gateway, so JwtException handling lives there.

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<?>> handleAccessDeniedException(AccessDeniedException e) {
        ApiError apiError = ApiError.builder().message("Access denied").build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiResponse<>(apiError));
    }


    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleException(Exception e) {
        String message = e.getLocalizedMessage();
        ApiError apiError=ApiError.builder().message(message).build();
        ApiResponse<?> apiResponse=new ApiResponse<>(apiError);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(apiResponse);
    }

    public ApiResponse<?> buildApiResponse(ApiError error){
        return new ApiResponse<>(error);
    }
}
