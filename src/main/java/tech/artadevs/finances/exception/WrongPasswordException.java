package tech.artadevs.finances.exception;

import org.springframework.security.authentication.BadCredentialsException;

/** Somebody who is logged in, and did not confirm it with the right password */
public class WrongPasswordException extends BadCredentialsException {
    public WrongPasswordException() {
        super("The current password is wrong.");
    }
}
