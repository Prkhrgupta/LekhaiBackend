package in.lekhai.error.controller.shipto.exception;

import in.lekhai.error.controller.LekhaiClientException;
import org.springframework.http.HttpStatus;

public class ShipToAlreadyExistsException extends LekhaiClientException {
    public ShipToAlreadyExistsException(String name) {
        super(String.format("A ship-to named '%s' already exists.", name), HttpStatus.CONFLICT);
    }
}
