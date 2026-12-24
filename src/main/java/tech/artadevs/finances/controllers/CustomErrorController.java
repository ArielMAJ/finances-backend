package tech.artadevs.finances.controllers;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import tech.artadevs.finances.dtos.ApiErrorDto;

/** Answers what fails before it gets to a controller */
@Controller
public class CustomErrorController implements ErrorController {

    // It answers the errors of every method, and changes nothing
    // nosemgrep: java.spring.security.unrestricted-request-mapping.unrestricted-request-mapping
    @RequestMapping(value = "/error", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> handleErrorHtml(HttpServletRequest request) {
        HttpStatus status = getStatus(request);
        return ResponseEntity.status(status)
                .contentType(MediaType.TEXT_HTML)
                .body("<h1>" + status.getReasonPhrase() + "</h1>");
    }

    // nosemgrep: java.spring.security.unrestricted-request-mapping.unrestricted-request-mapping
    @RequestMapping("/error")
    public ResponseEntity<ApiErrorDto> handleError(HttpServletRequest request) {
        HttpStatus status = getStatus(request);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiErrorDto(status == HttpStatus.NOT_FOUND ? "Not found." : status.getReasonPhrase() + "."));
    }

    private HttpStatus getStatus(HttpServletRequest request) {
        Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = code instanceof Integer number ? HttpStatus.resolve(number) : null;
        return status == null ? HttpStatus.NOT_FOUND : status;
    }
}
