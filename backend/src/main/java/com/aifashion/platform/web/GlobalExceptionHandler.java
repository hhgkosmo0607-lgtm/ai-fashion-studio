package com.aifashion.platform.web;

import java.net.URI;

import com.aifashion.platform.DomainException;
import com.aifashion.platform.NotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps domain errors to RFC 9457 problem details; the only place that knows about HTTP status codes.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(NotFoundException.class)
	ProblemDetail notFound(NotFoundException e) {
		return problem(HttpStatus.NOT_FOUND, e);
	}

	@ExceptionHandler(DomainException.class)
	ProblemDetail domain(DomainException e) {
		return problem(HttpStatus.UNPROCESSABLE_CONTENT, e);
	}

	/** Someone else saved the same record first (optimistic locking). */
	@ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
	ProblemDetail conflict(RuntimeException e) {
		return problem(HttpStatus.CONFLICT, new DomainException("CONFLICT", "changed concurrently, reload and retry"));
	}

	/** Value objects reject bad input in their constructors (crop boxes, colors...). */
	@ExceptionHandler(IllegalArgumentException.class)
	ProblemDetail badInput(IllegalArgumentException e) {
		return problem(HttpStatus.BAD_REQUEST, new DomainException("BAD_INPUT", e.getMessage()));
	}

	/** Anything unexpected: the phone gets a stable code, the details stay in the server log. */
	@ExceptionHandler(RuntimeException.class)
	ProblemDetail unexpected(RuntimeException e) {
		logger.error("unexpected error", e);
		return problem(HttpStatus.INTERNAL_SERVER_ERROR, new DomainException("INTERNAL", "unexpected server error"));
	}

	private static ProblemDetail problem(HttpStatus status, DomainException e) {
		ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, e.getMessage());
		detail.setType(URI.create("urn:aifashion:error:" + e.code().toLowerCase()));
		detail.setTitle(e.code());
		detail.setProperty("code", e.code());
		return detail;
	}

}
