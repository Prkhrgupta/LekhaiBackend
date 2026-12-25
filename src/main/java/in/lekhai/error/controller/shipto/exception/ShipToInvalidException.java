package in.lekhai.error.controller.shipto.exception;

import in.lekhai.error.controller.LekhaiClientException;
import org.springframework.http.HttpStatus;

/**
 * The request is well-formed but breaks a ship-to rule (unknown state, ledger outside the allowed party groups).
 */
public class ShipToInvalidException extends LekhaiClientException {
    public ShipToInvalidException(String message) {
        super(message, HttpStatus.UNPROCESSABLE_ENTITY);
    }
}
