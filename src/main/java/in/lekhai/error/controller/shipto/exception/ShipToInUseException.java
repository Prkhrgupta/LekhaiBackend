package in.lekhai.error.controller.shipto.exception;

import in.lekhai.error.controller.LekhaiClientException;
import org.springframework.http.HttpStatus;

public class ShipToInUseException extends LekhaiClientException {
    public ShipToInUseException() {
        super("This ship-to cannot be deleted because sales invoices are using it.", HttpStatus.CONFLICT);
    }
}
