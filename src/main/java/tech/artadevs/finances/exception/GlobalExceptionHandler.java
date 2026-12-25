package tech.artadevs.finances.exception;

import org.springframework.web.servlet.resource.NoResourceFoundException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import tech.artadevs.finances.dtos.ApiErrorDto;

@ControllerAdvice
public class GlobalExceptionHandler {
        private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

        @ExceptionHandler(ResourceConflictException.class)
        public ResponseEntity<Object> handleResourceConflict(ResourceConflictException ex) {
                return ResponseEntity
                                .status(HttpStatus.CONFLICT)
                                .body(new ApiErrorDto(ex.getMessage()));
        }

        @ExceptionHandler(ResourceNotFoundException.class)
        public ResponseEntity<Object> handleResourceNotFound(ResourceNotFoundException ex) {
                return ResponseEntity
                                .status(HttpStatus.NOT_FOUND)
                                .body(new ApiErrorDto(ex.getMessage()));
        }

        @ExceptionHandler(JwtException.class)
        public ResponseEntity<Object> handleJwtException(JwtException ex, HttpServletRequest request) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                .body(new ApiErrorDto("Invalid or expired JWT token."));
        }

        @ExceptionHandler(WrongPasswordException.class)
        public ResponseEntity<Object> handleWrongPassword(WrongPasswordException ex) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                                .body(new ApiErrorDto(ex.getMessage()));
        }

        /** The message of Spring says how the application looks for files */
        @ExceptionHandler(NoResourceFoundException.class)
        public ResponseEntity<Object> handleUnknownAddress(NoResourceFoundException ex) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                                .body(new ApiErrorDto("Not found."));
        }

        @ExceptionHandler(AuthenticationException.class)
        public ResponseEntity<Object> handleAuthenticationException(AuthenticationException ex,
                        HttpServletRequest request) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                .body(new ApiErrorDto("Invalid authentication input."));
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                        HttpServletRequest request) {

                Map<String, List<String>> body = new HashMap<>();

                List<String> errors = ex.getBindingResult()
                                .getFieldErrors()
                                .stream()
                                .map(DefaultMessageSourceResolvable::getDefaultMessage)
                                .collect(Collectors.toList());

                body.put("detail", errors);

                return new ResponseEntity<>(body, HttpStatus.BAD_REQUEST);
        }

        @ExceptionHandler(ConstraintViolationException.class)
        public ResponseEntity<Object> constraintViolationException(ConstraintViolationException ex,
                        HttpServletRequest request) {
                List<String> errors = new ArrayList<>();

                ex.getConstraintViolations().forEach(cv -> errors.add(cv.getMessage()));

                return ResponseEntity
                                .status(HttpStatus.BAD_REQUEST)
                                .body(new ApiErrorDto(errors.toString()));
        }

        @ExceptionHandler(TooManyAttemptsException.class)
        public ResponseEntity<Object> handleTooManyAttempts(TooManyAttemptsException ex) {
                return ResponseEntity
                                .status(HttpStatus.TOO_MANY_REQUESTS)
                                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfter().toSeconds()))
                                .body(new ApiErrorDto(ex.getMessage()));
        }

        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<Object> handleUnreadableMessage(HttpMessageNotReadableException ex) {
                return ResponseEntity
                                .status(HttpStatus.BAD_REQUEST)
                                .body(new ApiErrorDto("The request body is missing or invalid."));
        }

        @ExceptionHandler(MethodArgumentTypeMismatchException.class)
        public ResponseEntity<Object> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
                return ResponseEntity
                                .status(HttpStatus.BAD_REQUEST)
                                .body(new ApiErrorDto("Invalid value for '" + ex.getName() + "'."));
        }

        /** Two requests can pass the checks at the same time, and then the database refuses the second one */
        @ExceptionHandler(DataIntegrityViolationException.class)
        public ResponseEntity<Object> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
                logger.warn("The database refused a change: {}", ex.getClass().getSimpleName());
                return ResponseEntity
                                .status(HttpStatus.CONFLICT)
                                .body(new ApiErrorDto("The data conflicts with what is already saved."));
        }

        /** Redis or the database did not answer */
        @ExceptionHandler({ DataAccessResourceFailureException.class, QueryTimeoutException.class,
                        RedisSystemException.class })
        public ResponseEntity<Object> handleUnavailable(DataAccessException ex) {
                logger.error("What the application depends on did not answer", ex);
                return ResponseEntity
                                .status(HttpStatus.SERVICE_UNAVAILABLE)
                                .body(new ApiErrorDto("The service is unavailable. Try again in a while."));
        }

        @ExceptionHandler(Exception.class)
        public ResponseEntity<Object> handleGenericException(Exception ex) {
                // The errors of Spring itself, such as a method that is not allowed, know their status
                if (ex instanceof ErrorResponse errorResponse && !errorResponse.getStatusCode().is5xxServerError())
                        return ResponseEntity
                                        .status(errorResponse.getStatusCode())
                                        .headers(errorResponse.getHeaders())
                                        .body(new ApiErrorDto(errorResponse.getBody().getDetail()));

                logger.error("Unexpected error", ex);
                return ResponseEntity
                                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(new ApiErrorDto("An unexpected error occurred."));
        }
}
