package com.los.branchException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
@ResponseStatus(HttpStatus.CONFLICT)
public class DuplicateBranchException extends RuntimeException { public DuplicateBranchException(String field, String value) { super("A branch with " + field + " '" + value + "' already exists"); } }
