package exception;

public class CheckViolationException extends ConstraintViolationException{
     public CheckViolationException(String message, Throwable cause){super(message,cause);}
}
