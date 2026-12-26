package in.lekhai.error.controller.shipto.exception;

import in.lekhai.error.controller.LekhaiClientException;
import org.springframework.http.HttpStatus;

public class ShipToNotFoundException extends LekhaiClientException {
    public ShipToNotFoundException() {
        super("Ship-to address not found.", HttpStatus.NOT_FOUND);
    }
}
